/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.service.impl;

import com.liferay.portal.kernel.dao.jdbc.DataAccess;
import com.liferay.portal.kernel.dao.orm.QueryUtil;
import com.liferay.portal.kernel.model.Release;
import com.liferay.portal.kernel.model.ReleaseConstants;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.upgrade.util.UpgradeProcessUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

/**
 * @author Jorge Avalos
 */
public class ReleaseLocalServiceImplTest {

	@ClassRule
	public static LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Before
	public void setUp() {
		UpgradeProcessUtil.setDescribe(true);
	}

	@After
	public void tearDown() {
		UpgradeProcessUtil.setDescribe(false);
	}

	@Test
	public void testFetchRelease() throws Exception {
		String servletContextName = RandomTestUtil.randomString();

		PreparedStatement preparedStatement = _mockPreparedStatement(
			servletContextName);

		Connection connection = _mockConnection(
			_mockDatabaseMetaData(true, false), preparedStatement);

		try (MockedStatic<DataAccess> dataAccessMockedStatic =
				Mockito.mockStatic(DataAccess.class)) {

			dataAccessMockedStatic.when(
				DataAccess::getConnection
			).thenReturn(
				connection
			);

			ReleaseLocalServiceImpl releaseLocalServiceImpl =
				new ReleaseLocalServiceImpl();

			Release release = releaseLocalServiceImpl.fetchRelease(
				StringUtil.toUpperCase(servletContextName));

			Assert.assertEquals(
				servletContextName, release.getServletContextName());

			Mockito.verify(
				preparedStatement
			).setObject(
				1, StringUtil.toLowerCase(servletContextName)
			);

			Assert.assertTrue(
				StringUtil.endsWith(
					_getSQL(connection),
					" where lower(servletContextName) = ?"));
		}
	}

	@Test
	public void testGetReleases() throws Exception {
		_testGetReleases(false, false);
		_testGetReleases(false, true);
		_testGetReleases(true, false);
	}

	private Connection _mockConnection(
			DatabaseMetaData databaseMetaData,
			PreparedStatement preparedStatement)
		throws Exception {

		Connection connection = Mockito.mock(Connection.class);

		Mockito.when(
			connection.getMetaData()
		).thenReturn(
			databaseMetaData
		);

		Mockito.when(
			connection.prepareStatement(Mockito.anyString())
		).thenReturn(
			preparedStatement
		);

		return connection;
	}

	private DatabaseMetaData _mockDatabaseMetaData(
			boolean storesLowerCaseIdentifiers,
			boolean storesUpperCaseIdentifiers)
		throws Exception {

		DatabaseMetaData databaseMetaData = Mockito.mock(
			DatabaseMetaData.class);

		Mockito.when(
			databaseMetaData.storesLowerCaseIdentifiers()
		).thenReturn(
			storesLowerCaseIdentifiers
		);

		Mockito.when(
			databaseMetaData.storesUpperCaseIdentifiers()
		).thenReturn(
			storesUpperCaseIdentifiers
		);

		Set<String> columnNames = new HashSet<>();

		for (String columnName : _COLUMN_NAMES) {
			if (storesLowerCaseIdentifiers) {
				columnName = StringUtil.toLowerCase(columnName);
			}
			else if (storesUpperCaseIdentifiers) {
				columnName = StringUtil.toUpperCase(columnName);
			}

			columnNames.add(columnName);
		}

		Mockito.when(
			databaseMetaData.getColumns(
				Mockito.any(), Mockito.any(), Mockito.anyString(),
				Mockito.anyString())
		).thenAnswer(
			invocation -> {
				ResultSet resultSet = Mockito.mock(ResultSet.class);

				Mockito.when(
					resultSet.next()
				).thenReturn(
					columnNames.contains(invocation.getArgument(3))
				);

				return resultSet;
			}
		);

		return databaseMetaData;
	}

	private PreparedStatement _mockPreparedStatement(String servletContextName)
		throws Exception {

		ResultSet resultSet = Mockito.mock(ResultSet.class);

		Mockito.when(
			resultSet.next()
		).thenReturn(
			true, false
		);

		Mockito.when(
			resultSet.getString("schemaVersion")
		).thenReturn(
			_SCHEMA_VERSION
		);

		Mockito.when(
			resultSet.getString("servletContextName")
		).thenReturn(
			servletContextName
		);

		PreparedStatement preparedStatement = Mockito.mock(
			PreparedStatement.class);

		Mockito.when(
			preparedStatement.executeQuery()
		).thenReturn(
			resultSet
		);

		return preparedStatement;
	}

	private String _getSQL(Connection connection) throws Exception {
		ArgumentCaptor<String> argumentCaptor = ArgumentCaptor.forClass(
			String.class);

		Mockito.verify(
			connection
		).prepareStatement(
			argumentCaptor.capture()
		);

		return argumentCaptor.getValue();
	}

	private void _testGetReleases(
			boolean storesLowerCaseIdentifiers,
			boolean storesUpperCaseIdentifiers)
		throws Exception {

		String servletContextName = RandomTestUtil.randomString();

		Connection connection = _mockConnection(
			_mockDatabaseMetaData(
				storesLowerCaseIdentifiers, storesUpperCaseIdentifiers),
			_mockPreparedStatement(servletContextName));

		try (MockedStatic<DataAccess> dataAccessMockedStatic =
				Mockito.mockStatic(DataAccess.class)) {

			dataAccessMockedStatic.when(
				DataAccess::getConnection
			).thenReturn(
				connection
			);

			ReleaseLocalServiceImpl releaseLocalServiceImpl =
				new ReleaseLocalServiceImpl();

			List<Release> releases = releaseLocalServiceImpl.getReleases(
				QueryUtil.ALL_POS, QueryUtil.ALL_POS);

			Assert.assertEquals(releases.toString(), 1, releases.size());

			Release release = releases.get(0);

			Assert.assertEquals(_SCHEMA_VERSION, release.getSchemaVersion());
			Assert.assertEquals(
				servletContextName, release.getServletContextName());
			Assert.assertEquals(
				ReleaseConstants.STATE_GOOD, release.getState());

			String sql = _getSQL(connection);

			Assert.assertFalse(sql, sql.contains("versionDisplayName"));

			for (String columnName : _COLUMN_NAMES) {
				Assert.assertTrue(sql, sql.contains(columnName));
			}
		}
	}

	private static final String[] _COLUMN_NAMES = {
		"buildDate", "buildNumber", "createDate", "modifiedDate",
		"mvccVersion", "releaseId", "schemaVersion", "servletContextName",
		"testString", "verified"
	};

	private static final String _SCHEMA_VERSION =
		RandomTestUtil.randomString();

}