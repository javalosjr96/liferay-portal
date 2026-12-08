/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.kernel.upgrade;

import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.dao.db.DBType;
import com.liferay.portal.kernel.dao.db.DBTypeToSQLMap;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.StringUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Luis Ortiz Fuentes
 */
public class UpgradeProcessFactory {

	public static UpgradeProcess addColumns(
		String tableName, String... columnDefinitions) {

		List<Map<String, Object>> operations = new ArrayList<>();

		for (String columnDefinition : columnDefinitions) {
			Map<String, Object> operation = HashMapBuilder.<String, Object>put(
				"columnName", columnDefinition
			).put(
				"op", "addColumn"
			).put(
				"tableName", tableName
			).build();

			operation.put("columnType", null);

			int index = columnDefinition.indexOf(StringPool.SPACE);

			if (index != -1) {
				operation.put(
					"columnName", columnDefinition.substring(0, index));
				operation.put(
					"columnType", columnDefinition.substring(index + 1));
			}

			operations.add(operation);
		}

		return new DescribableUpgradeProcess(
			operations,
			_getUpgradeInfo(
				tableName,
				"add the columns " + Arrays.toString(columnDefinitions))) {

			@Override
			protected void doUpgrade() throws Exception {
				for (String columnDefinition : columnDefinitions) {
					alterTableAddColumn(
						tableName,
						columnDefinition.substring(
							0, columnDefinition.indexOf(StringPool.SPACE)),
						columnDefinition.substring(
							columnDefinition.indexOf(StringPool.SPACE) + 1));
				}
			}

		};
	}

	public static UpgradeProcess alterColumnName(
		String tableName, String oldColumnName, String newColumnName) {

		return new DescribableUpgradeProcess(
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
			_getUpgradeInfo(
				tableName,
				StringBundler.concat(
					"alter the name of the column ", oldColumnName, " to ",
					newColumnName))) {

			@Override
			protected void doUpgrade() throws Exception {
				alterColumnName(tableName, oldColumnName, newColumnName);
			}

		};
	}

	public static UpgradeProcess alterColumnType(
		String tableName, String columnName, String newColumnType) {

		return new DescribableUpgradeProcess(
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
			_getUpgradeInfo(
				tableName,
				StringBundler.concat(
					"alter the type of the column ", columnName, " to ",
					newColumnType))) {

			@Override
			protected void doUpgrade() throws Exception {
				alterColumnType(tableName, columnName, newColumnType);
			}

		};
	}

	public static UpgradeProcess dropColumns(
		String tableName, String... columnNames) {

		List<Map<String, Object>> operations = new ArrayList<>();

		for (String columnName : columnNames) {
			operations.add(
				HashMapBuilder.<String, Object>put(
					"columnName", columnName
				).put(
					"op", "dropColumn"
				).put(
					"tableName", tableName
				).build());
		}

		return new DescribableUpgradeProcess(
			operations,
			_getUpgradeInfo(
				tableName,
				"drop the columns " + Arrays.toString(columnNames))) {

			@Override
			protected void doUpgrade() throws Exception {
				for (String columnName : columnNames) {
					alterTableDropColumn(tableName, columnName);
				}
			}

		};
	}

	public static UpgradeProcess dropTables(String... tableNames) {
		List<Map<String, Object>> operations = new ArrayList<>();

		for (String tableName : tableNames) {
			operations.add(
				HashMapBuilder.<String, Object>put(
					"op", "dropTable"
				).put(
					"tableName", tableName
				).build());
		}

		return new DescribableUpgradeProcess(
			operations,
			_getUpgradeInfo("drop tables " + Arrays.toString(tableNames))) {

			@Override
			protected void doUpgrade() throws Exception {
				for (String tableName : tableNames) {
					dropTable(tableName);
				}
			}

		};
	}

	public static UpgradeProcess runSQL(DBTypeToSQLMap... dbTypeToSQLMaps) {
		List<Map<String, Object>> operations = new ArrayList<>();

		for (DBTypeToSQLMap dbTypeToSQLMap : dbTypeToSQLMaps) {
			Map<String, String> dbmsSQLs = new HashMap<>();

			Map<DBType, String> sqls = dbTypeToSQLMap.getSQLs();

			for (Map.Entry<DBType, String> entry : sqls.entrySet()) {
				DBType dbType = entry.getKey();

				dbmsSQLs.put(dbType.getName(), entry.getValue());
			}

			Map<String, Object> operation = _getSQLOperation(
				dbTypeToSQLMap.getDefaultSQL());

			operation.put("dbmsSQL", Collections.unmodifiableMap(dbmsSQLs));

			operations.add(operation);
		}

		return new DescribableUpgradeProcess(
			operations, _getUpgradeInfo("run SQL updates")) {

			@Override
			protected void doUpgrade() throws Exception {
				for (DBTypeToSQLMap dbTypeToSQLMap : dbTypeToSQLMaps) {
					runSQL(dbTypeToSQLMap);
				}
			}

		};
	}

	public static UpgradeProcess runSQL(String... sqls) {
		List<Map<String, Object>> operations = new ArrayList<>();

		for (String sql : sqls) {
			operations.add(_getSQLOperation(sql));
		}

		return new DescribableUpgradeProcess(
			operations, _getUpgradeInfo("run SQL updates")) {

			@Override
			protected void doUpgrade() throws Exception {
				for (String sql : sqls) {
					runSQL(sql);
				}
			}

		};
	}

	private static String _getCaller() {
		Thread thread = Thread.currentThread();

		for (StackTraceElement stackTraceElement : thread.getStackTrace()) {
			String className = stackTraceElement.getClassName();

			if (!className.equals(Thread.class.getName()) &&
				!className.equals(UpgradeProcessFactory.class.getName())) {

				return className + ":" + stackTraceElement.getLineNumber();
			}
		}

		return UpgradeProcessFactory.class.getName();
	}

	private static Map<String, Object> _getSQLOperation(String sql) {
		String op = "customChange";

		if (_isDML(sql)) {
			op = "dataMigration";
		}

		return HashMapBuilder.<String, Object>put(
			"op", op
		).put(
			"sql", sql
		).build();
	}

	private static String _getUpgradeInfo(String message) {
		return _getUpgradeInfo(null, "Modifying schema to " + message);
	}

	private static String _getUpgradeInfo(String tableName, String message) {
		String caller = _getCaller();

		if (tableName == null) {
			return caller + " - " + message;
		}

		return StringBundler.concat(
			caller, " - Modifying table ", tableName, " to ", message);
	}

	private static boolean _isDML(String sql) {
		if (sql == null) {
			return false;
		}

		String lowerCaseSQL = StringUtil.toLowerCase(sql.stripLeading());

		for (String keyword : _DML_KEYWORDS) {
			if (lowerCaseSQL.startsWith(keyword) &&
				(lowerCaseSQL.length() > keyword.length()) &&
				Character.isWhitespace(lowerCaseSQL.charAt(keyword.length()))) {

				return true;
			}
		}

		return false;
	}

	private static final String[] _DML_KEYWORDS = {
		"delete", "insert", "update"
	};

	private abstract static class DescribableUpgradeProcess
		extends UpgradeProcess implements DescribableUpgradeStep {

		@Override
		public List<Map<String, Object>> getOperations() {
			return _operations;
		}

		private DescribableUpgradeProcess(
			List<Map<String, Object>> operations, String upgradeInfo) {

			super(upgradeInfo);

			List<Map<String, Object>> unmodifiableOperations =
				new ArrayList<>();

			for (Map<String, Object> operation : operations) {
				unmodifiableOperations.add(
					Collections.unmodifiableMap(operation));
			}

			_operations = Collections.unmodifiableList(unmodifiableOperations);
		}

		private final List<Map<String, Object>> _operations;

	}

}