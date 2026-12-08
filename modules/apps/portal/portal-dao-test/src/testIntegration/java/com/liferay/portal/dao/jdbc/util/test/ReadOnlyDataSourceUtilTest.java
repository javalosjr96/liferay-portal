/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.dao.jdbc.util.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.petra.function.UnsafeRunnable;
import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.dao.jdbc.util.ReadOnlyDataSourceUtil;
import com.liferay.portal.kernel.dao.db.DB;
import com.liferay.portal.kernel.dao.db.DBInspector;
import com.liferay.portal.kernel.dao.db.DBManagerUtil;
import com.liferay.portal.kernel.dao.jdbc.DataAccess;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.upgrade.recorder.UpgradeSQLRecorder;
import com.liferay.portal.kernel.upgrade.util.UpgradeProcessUtil;
import com.liferay.portal.kernel.util.InfrastructureUtil;
import com.liferay.portal.test.log.LogCapture;
import com.liferay.portal.test.log.LoggerTestUtil;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import java.util.List;

import javax.sql.DataSource;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author Jorge Avalos
 */
@RunWith(Arquillian.class)
public class ReadOnlyDataSourceUtilTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Before
	public void setUp() throws Exception {
		_db = DBManagerUtil.getDB();

		_tableName = "ReadOnlyTest" + RandomTestUtil.randomInt();

		_db.runSQL(
			"create table " + _tableName + " (id LONG not null primary key)");
		_db.runSQL("insert into " + _tableName + " values (1)");
	}

	@After
	public void tearDown() throws Exception {
		try (Connection connection = DataAccess.getConnection()) {
			DBInspector dbInspector = new DBInspector(connection);

			for (String tableName :
					new String[] {_tableName, _tableName + "Copy"}) {

				if (!dbInspector.hasTable(tableName)) {
					continue;
				}

				_db.runSQL("drop table " + tableName);
			}
		}
	}

	@Test
	public void testWrapDataSource() throws Exception {
		String copyTableName = _tableName + "Copy";

		String createTableSQL =
			"create table " + copyTableName + " (id bigint)";
		String selectIntoSQL = StringBundler.concat(
			"select * into ", copyTableName, " from ", _tableName);

		String deleteSQL = "delete from " + _tableName;
		String insertReturningSQL =
			"insert into " + _tableName + " values (2) returning id";
		String insertSQL = "insert into " + _tableName + " values (3)";
		String updateSQL = "update " + _tableName + " set id = 4";
		String withDeleteSQL = StringBundler.concat(
			"with deleted as (delete from ", _tableName,
			" returning id) select * from deleted");

		DataSource dataSource = _wrapDataSource(
			InfrastructureUtil.getDataSource());

		try (Connection connection = dataSource.getConnection();
			LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				ReadOnlyDataSourceUtil.class.getName(), LoggerTestUtil.OFF);
			PreparedStatement preparedStatement = connection.prepareStatement(
				insertReturningSQL);
			Statement statement = connection.createStatement()) {

			try (ResultSet resultSet = statement.executeQuery(
					"select count(*) from " + _tableName)) {

				Assert.assertTrue(resultSet.next());
				Assert.assertEquals(1, resultSet.getInt(1));
			}

			_assertRejected(() -> statement.execute(createTableSQL));
			_assertRejected(() -> statement.execute(selectIntoSQL));
			_assertRejected(() -> statement.executeLargeUpdate(deleteSQL));
			_assertRejected(() -> statement.executeQuery(withDeleteSQL));
			_assertRejected(() -> statement.executeUpdate(insertSQL));
			_assertRejected(preparedStatement::executeQuery);

			statement.addBatch(updateSQL);

			_assertRejected(statement::executeBatch);
		}

		try (Connection connection = DataAccess.getConnection()) {
			DBInspector dbInspector = new DBInspector(connection);

			Assert.assertFalse(dbInspector.hasTable(copyTableName));

			try (PreparedStatement preparedStatement =
					connection.prepareStatement(
						"select id from " + _tableName)) {

				try (ResultSet resultSet = preparedStatement.executeQuery()) {
					Assert.assertTrue(resultSet.next());
					Assert.assertEquals(1, resultSet.getLong("id"));
					Assert.assertFalse(resultSet.next());
				}
			}
		}

		List<String> rejectedSQLs = TransformUtil.transform(
			ReadOnlyDataSourceUtil.getRejectedSQLs(),
			UpgradeSQLRecorder.FailedSQL::getSQL);

		for (String sql :
				new String[] {
					createTableSQL, deleteSQL, insertReturningSQL, insertSQL,
					selectIntoSQL, updateSQL, withDeleteSQL
				}) {

			Assert.assertTrue(
				rejectedSQLs.toString(), rejectedSQLs.contains(sql));
		}
	}

	private void _assertRejected(UnsafeRunnable<SQLException> unsafeRunnable) {
		try {
			unsafeRunnable.run();

			Assert.fail();
		}
		catch (SQLException sqlException) {
			String message = sqlException.getMessage();

			Assert.assertTrue(message.startsWith("Unable to run \""));
		}
	}

	private DataSource _wrapDataSource(DataSource dataSource) {
		boolean describe = UpgradeProcessUtil.isDescribe();

		try {
			UpgradeProcessUtil.setDescribe(true);

			return ReadOnlyDataSourceUtil.wrapDataSource(dataSource);
		}
		finally {
			UpgradeProcessUtil.setDescribe(describe);
		}
	}

	private DB _db;
	private String _tableName;

}