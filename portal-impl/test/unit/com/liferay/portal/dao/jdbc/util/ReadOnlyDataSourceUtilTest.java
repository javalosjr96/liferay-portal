/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.dao.jdbc.util;

import com.liferay.petra.function.UnsafeRunnable;
import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.upgrade.recorder.UpgradeSQLRecorder;
import com.liferay.portal.kernel.upgrade.util.UpgradeProcessUtil;
import com.liferay.portal.test.log.LogCapture;
import com.liferay.portal.test.log.LogEntry;
import com.liferay.portal.test.log.LoggerTestUtil;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import java.util.List;

import javax.sql.DataSource;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;

import org.mockito.Mockito;

/**
 * @author Jorge Avalos
 */
public class ReadOnlyDataSourceUtilTest {

	@ClassRule
	@Rule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Test
	public void testIsSelect() {
		Assert.assertTrue(_isSelect("select 1"));
		Assert.assertTrue(_isSelect("SELECT * FROM Release_"));
		Assert.assertTrue(_isSelect("  (select 1) union (select 2)"));
		Assert.assertTrue(_isSelect("/* into; */ select 1"));
		Assert.assertTrue(_isSelect("-- into;\nselect 1"));
		Assert.assertTrue(_isSelect("select 'into; delete' from Release_"));
		Assert.assertTrue(_isSelect("select \"into\" from Release_"));
		Assert.assertTrue(_isSelect("select 1;"));

		Assert.assertFalse(_isSelect("insert into Release_ values (1)"));
		Assert.assertFalse(_isSelect("update Release_ set state_ = 1"));
		Assert.assertFalse(_isSelect("delete from Release_"));
		Assert.assertFalse(_isSelect("create table Foo (id_ LONG)"));
		Assert.assertFalse(_isSelect("drop table Foo"));
		Assert.assertFalse(
			_isSelect(
				"insert into Release_ (releaseId) values (1) returning " +
					"releaseId"));
		Assert.assertFalse(
			_isSelect(
				"with deleted as (delete from Release_ returning releaseId) " +
					"select * from deleted"));
		Assert.assertFalse(_isSelect("with x as (select 1) select * from x"));
		Assert.assertFalse(_isSelect("select * into Foo from Release_"));
		Assert.assertFalse(_isSelect("select 1; delete from Release_"));
		Assert.assertFalse(_isSelect("values (1)"));
		Assert.assertFalse(_isSelect("show server_encoding"));
		Assert.assertFalse(_isSelect("select 'unterminated"));
		Assert.assertFalse(_isSelect("select 1 /* unterminated"));
	}

	@Test
	public void testWrapDataSource() throws Exception {
		Connection connection = Mockito.mock(Connection.class);

		DataSource dataSource = Mockito.mock(DataSource.class);

		Mockito.when(
			dataSource.getConnection()
		).thenReturn(
			connection
		);

		Assert.assertSame(
			dataSource, ReadOnlyDataSourceUtil.wrapDataSource(dataSource));

		DataSource readOnlyDataSource = _wrapDataSource(dataSource);

		Assert.assertNotSame(dataSource, readOnlyDataSource);

		String tableName = "Foo" + RandomTestUtil.randomInt();

		String selectSQL = "select * from " + tableName;

		PreparedStatement preparedStatement = Mockito.mock(
			PreparedStatement.class);

		Mockito.when(
			connection.prepareStatement(selectSQL)
		).thenReturn(
			preparedStatement
		);

		Statement statement = Mockito.mock(Statement.class);

		Mockito.when(
			connection.createStatement()
		).thenReturn(
			statement
		);

		String insertSQL = "insert into " + tableName + " values (1)";

		try (Connection readOnlyConnection = readOnlyDataSource.getConnection();
			LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				ReadOnlyDataSourceUtil.class.getName(), LoggerTestUtil.ERROR)) {

			_assertRejected(() -> readOnlyConnection.prepareCall(selectSQL));
			_assertRejected(
				() -> readOnlyConnection.prepareStatement(
					selectSQL, ResultSet.TYPE_FORWARD_ONLY,
					ResultSet.CONCUR_UPDATABLE));

			PreparedStatement readOnlyPreparedStatement =
				readOnlyConnection.prepareStatement(selectSQL);

			Assert.assertSame(
				readOnlyConnection, readOnlyPreparedStatement.getConnection());
			Assert.assertArrayEquals(
				new int[0], readOnlyPreparedStatement.executeBatch());

			readOnlyPreparedStatement.executeQuery();

			Mockito.verify(
				preparedStatement
			).executeQuery();

			_assertRejected(
				() -> readOnlyPreparedStatement.executeUpdate(insertSQL));

			Mockito.verify(
				preparedStatement, Mockito.never()
			).executeUpdate(
				Mockito.anyString()
			);

			Statement readOnlyStatement = readOnlyConnection.createStatement();

			_assertRejected(() -> readOnlyStatement.executeLargeUpdate(insertSQL));

			readOnlyStatement.addBatch(insertSQL);

			_assertRejected(readOnlyStatement::executeLargeBatch);

			Mockito.verify(
				statement, Mockito.never()
			).executeLargeBatch();

			List<LogEntry> logEntries = logCapture.getLogEntries();

			Assert.assertEquals(logEntries.toString(), 2, logEntries.size());
		}

		List<String> sqls = TransformUtil.transform(
			ReadOnlyDataSourceUtil.getRejectedSQLs(),
			UpgradeSQLRecorder.FailedSQL::getSQL);

		Assert.assertTrue(sqls.toString(), sqls.contains(insertSQL));
		Assert.assertTrue(sqls.toString(), sqls.contains(selectSQL));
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

	private boolean _isSelect(String sql) {
		return ReflectionTestUtil.invoke(
			ReadOnlyDataSourceUtil.class, "_isSelect",
			new Class<?>[] {String.class}, sql);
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

}