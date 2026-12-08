/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.kernel.upgrade;

import com.liferay.portal.kernel.dao.db.DBType;
import com.liferay.portal.kernel.dao.db.DBTypeToSQLMap;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.util.HashMapBuilder;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.Assert;
import org.junit.Test;

/**
 * @author Jorge Avalos
 */
public class UpgradeProcessFactoryTest {

	@Test
	public void testAddColumns() {
		String columnName1 = RandomTestUtil.randomString();
		String columnName2 = RandomTestUtil.randomString();
		String tableName = RandomTestUtil.randomString();

		DescribableUpgradeStep describableUpgradeStep =
			(DescribableUpgradeStep)UpgradeProcessFactory.addColumns(
				tableName, columnName1 + " LONG default 0 not null",
				columnName2 + " VARCHAR(75) null");

		Assert.assertEquals(
			Arrays.asList(
				HashMapBuilder.<String, Object>put(
					"columnName", columnName1
				).put(
					"columnType", "LONG default 0 not null"
				).put(
					"op", "addColumn"
				).put(
					"tableName", tableName
				).build(),
				HashMapBuilder.<String, Object>put(
					"columnName", columnName2
				).put(
					"columnType", "VARCHAR(75) null"
				).put(
					"op", "addColumn"
				).put(
					"tableName", tableName
				).build()),
			describableUpgradeStep.getOperations());
	}

	@Test
	public void testAddColumnsWithoutColumnType() {
		String columnDefinition = RandomTestUtil.randomString();
		String tableName = RandomTestUtil.randomString();

		DescribableUpgradeStep describableUpgradeStep =
			(DescribableUpgradeStep)UpgradeProcessFactory.addColumns(
				tableName, columnDefinition);

		List<Map<String, Object>> operations =
			describableUpgradeStep.getOperations();

		Map<String, Object> operation = operations.get(0);

		Assert.assertEquals(columnDefinition, operation.get("columnName"));
		Assert.assertTrue(operation.containsKey("columnType"));
		Assert.assertNull(operation.get("columnType"));

		Assert.assertEquals(operations.toString(), 1, operations.size());
	}

	@Test
	public void testAlterColumnName() {
		String newColumnName = RandomTestUtil.randomString();
		String oldColumnName = RandomTestUtil.randomString();
		String tableName = RandomTestUtil.randomString();

		DescribableUpgradeStep describableUpgradeStep =
			(DescribableUpgradeStep)UpgradeProcessFactory.alterColumnName(
				tableName, oldColumnName, newColumnName);

		Assert.assertEquals(
			Collections.singletonList(
				HashMapBuilder.<String, Object>put(
					"newColumnName", newColumnName
				).put(
					"oldColumnName", oldColumnName
				).put(
					"op", "renameColumn"
				).put(
					"tableName", tableName
				).build()),
			describableUpgradeStep.getOperations());
	}

	@Test
	public void testAlterColumnType() {
		String columnName = RandomTestUtil.randomString();
		String newColumnType = "VARCHAR(" + RandomTestUtil.randomInt() + ")";
		String tableName = RandomTestUtil.randomString();

		DescribableUpgradeStep describableUpgradeStep =
			(DescribableUpgradeStep)UpgradeProcessFactory.alterColumnType(
				tableName, columnName, newColumnType);

		Assert.assertEquals(
			Collections.singletonList(
				HashMapBuilder.<String, Object>put(
					"columnName", columnName
				).put(
					"newColumnType", newColumnType
				).put(
					"op", "modifyDataType"
				).put(
					"tableName", tableName
				).build()),
			describableUpgradeStep.getOperations());
	}

	@Test
	public void testDropColumns() {
		String columnName1 = RandomTestUtil.randomString();
		String columnName2 = RandomTestUtil.randomString();
		String tableName = RandomTestUtil.randomString();

		DescribableUpgradeStep describableUpgradeStep =
			(DescribableUpgradeStep)UpgradeProcessFactory.dropColumns(
				tableName, columnName1, columnName2);

		Assert.assertEquals(
			Arrays.asList(
				HashMapBuilder.<String, Object>put(
					"columnName", columnName1
				).put(
					"op", "dropColumn"
				).put(
					"tableName", tableName
				).build(),
				HashMapBuilder.<String, Object>put(
					"columnName", columnName2
				).put(
					"op", "dropColumn"
				).put(
					"tableName", tableName
				).build()),
			describableUpgradeStep.getOperations());
	}

	@Test
	public void testDropTables() {
		String tableName1 = RandomTestUtil.randomString();
		String tableName2 = RandomTestUtil.randomString();

		DescribableUpgradeStep describableUpgradeStep =
			(DescribableUpgradeStep)UpgradeProcessFactory.dropTables(
				tableName1, tableName2);

		Assert.assertEquals(
			Arrays.asList(
				HashMapBuilder.<String, Object>put(
					"op", "dropTable"
				).put(
					"tableName", tableName1
				).build(),
				HashMapBuilder.<String, Object>put(
					"op", "dropTable"
				).put(
					"tableName", tableName2
				).build()),
			describableUpgradeStep.getOperations());
	}

	@Test
	public void testRunSQL() {
		String sql1 =
			"  Update " + RandomTestUtil.randomString() + " set a = 1";
		String sql2 = "create index IX_" + RandomTestUtil.randomString();
		String sql3 = "updateX " + RandomTestUtil.randomString();

		DescribableUpgradeStep describableUpgradeStep =
			(DescribableUpgradeStep)UpgradeProcessFactory.runSQL(
				sql1, sql2, sql3);

		List<Map<String, Object>> operations =
			describableUpgradeStep.getOperations();

		Assert.assertEquals(
			Arrays.asList(
				HashMapBuilder.<String, Object>put(
					"op", "dataMigration"
				).put(
					"sql", sql1
				).build(),
				HashMapBuilder.<String, Object>put(
					"op", "customChange"
				).put(
					"sql", sql2
				).build(),
				HashMapBuilder.<String, Object>put(
					"op", "customChange"
				).put(
					"sql", sql3
				).build()),
			operations);

		Assert.assertThrows(
			UnsupportedOperationException.class, () -> operations.remove(0));

		Map<String, Object> operation = operations.get(0);

		Assert.assertThrows(
			UnsupportedOperationException.class,
			() -> operation.put("op", "noop"));
	}

	@Test
	public void testRunSQLWithDBTypeToSQLMaps() {
		String defaultSQL1 =
			"delete from " + RandomTestUtil.randomString() + "\nwhere a = 1";

		DBTypeToSQLMap dbTypeToSQLMap1 = new DBTypeToSQLMap(defaultSQL1);

		String mySQLSQL = RandomTestUtil.randomString();

		dbTypeToSQLMap1.add(DBType.MYSQL, mySQLSQL);

		String oracleSQL = RandomTestUtil.randomString();

		dbTypeToSQLMap1.add(DBType.ORACLE, oracleSQL);

		String defaultSQL2 = RandomTestUtil.randomString();

		DBTypeToSQLMap dbTypeToSQLMap2 = new DBTypeToSQLMap(defaultSQL2);

		DescribableUpgradeStep describableUpgradeStep =
			(DescribableUpgradeStep)UpgradeProcessFactory.runSQL(
				dbTypeToSQLMap1, dbTypeToSQLMap2);

		Assert.assertEquals(
			Arrays.asList(
				HashMapBuilder.<String, Object>put(
					"dbmsSQL",
					HashMapBuilder.put(
						DBType.MYSQL.getName(), mySQLSQL
					).put(
						DBType.ORACLE.getName(), oracleSQL
					).build()
				).put(
					"op", "dataMigration"
				).put(
					"sql", defaultSQL1
				).build(),
				HashMapBuilder.<String, Object>put(
					"dbmsSQL", Collections.emptyMap()
				).put(
					"op", "customChange"
				).put(
					"sql", defaultSQL2
				).build()),
			describableUpgradeStep.getOperations());
	}

}