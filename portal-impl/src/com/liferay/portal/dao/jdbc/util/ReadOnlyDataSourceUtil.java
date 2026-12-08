/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.dao.jdbc.util;

import com.liferay.petra.string.CharPool;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.dao.jdbc.DataSourceWrapper;
import com.liferay.portal.kernel.dao.jdbc.util.ConnectionWrapper;
import com.liferay.portal.kernel.dao.jdbc.util.PreparedStatementWrapper;
import com.liferay.portal.kernel.dao.jdbc.util.StatementWrapper;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.upgrade.recorder.UpgradeSQLRecorder;
import com.liferay.portal.kernel.upgrade.util.UpgradeProcessUtil;
import com.liferay.portal.kernel.util.StringUtil;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.sql.DataSource;

/**
 * @author Jorge Avalos
 */
public class ReadOnlyDataSourceUtil {

	public static List<UpgradeSQLRecorder.FailedSQL> getRejectedSQLs() {
		synchronized (_rejectedSQLs) {
			return new ArrayList<>(_rejectedSQLs.values());
		}
	}

	public static DataSource wrapDataSource(DataSource dataSource) {
		if (!UpgradeProcessUtil.isDescribe()) {
			return dataSource;
		}

		return new DataSourceWrapper(dataSource) {

			@Override
			public Connection getConnection() throws SQLException {
				return _wrapConnection(super.getConnection());
			}

			@Override
			public Connection getConnection(String userName, String password)
				throws SQLException {

				return _wrapConnection(
					super.getConnection(userName, password));
			}

		};
	}

	private static void _checkResultSetConcurrency(
			int resultSetConcurrency, String sql)
		throws SQLException {

		if (resultSetConcurrency == ResultSet.CONCUR_UPDATABLE) {
			throw _reject(sql);
		}
	}

	private static String _getCaller() {
		Thread currentThread = Thread.currentThread();

		for (StackTraceElement stackTraceElement :
				currentThread.getStackTrace()) {

			if (!_isInfrastructureClassName(
					stackTraceElement.getClassName())) {

				return stackTraceElement.toString();
			}
		}

		return StringPool.BLANK;
	}

	private static boolean _isInfrastructureClassName(String className) {
		for (String prefix : _INFRASTRUCTURE_CLASS_NAME_PREFIXES) {
			if (className.startsWith(prefix)) {
				return true;
			}
		}

		return false;
	}

	private static boolean _isSelect(String sql) {
		String normalizedSQL = _removeCommentsAndLiterals(
			StringUtil.toLowerCase(sql));

		if (normalizedSQL == null) {
			return false;
		}

		normalizedSQL = StringUtil.trim(normalizedSQL);

		if (normalizedSQL.endsWith(StringPool.SEMICOLON)) {
			normalizedSQL = normalizedSQL.substring(
				0, normalizedSQL.length() - 1);
		}

		if (normalizedSQL.contains(StringPool.SEMICOLON)) {
			return false;
		}

		Matcher selectMatcher = _selectPattern.matcher(normalizedSQL);

		if (!selectMatcher.lookingAt()) {
			return false;
		}

		Matcher intoMatcher = _intoPattern.matcher(normalizedSQL);

		return !intoMatcher.find();
	}

	private static SQLException _reject(String sql) {
		SQLException sqlException = new SQLException(
			"Unable to run \"" + sql + "\" in describe mode");

		synchronized (_rejectedSQLs) {
			if (_rejectedSQLs.containsKey(sql)) {
				return sqlException;
			}

			_rejectedSQLs.put(
				sql,
				new UpgradeSQLRecorder.FailedSQL(
					"Rejected write from " + _getCaller(), sql));
		}

		if (_log.isErrorEnabled()) {
			_log.error(sqlException);
		}

		return sqlException;
	}

	private static String _removeCommentsAndLiterals(String sql) {
		int index = 0;

		StringBundler sb = new StringBundler();

		int startIndex = 0;

		while (index < sql.length()) {
			char c = sql.charAt(index);

			int endIndex = -1;

			if (sql.startsWith("--", index)) {
				endIndex = sql.indexOf(CharPool.NEW_LINE, index);

				if (endIndex == -1) {
					endIndex = sql.length();
				}
			}
			else if (sql.startsWith("/*", index)) {
				endIndex = sql.indexOf("*/", index + 2);

				if (endIndex == -1) {
					return null;
				}

				endIndex += 2;
			}
			else if ((c == CharPool.APOSTROPHE) || (c == CharPool.PRIME) ||
					 (c == CharPool.QUOTE)) {

				endIndex = sql.indexOf(c, index + 1);

				if (endIndex == -1) {
					return null;
				}

				endIndex++;
			}

			if (endIndex == -1) {
				index++;

				continue;
			}

			sb.append(sql.substring(startIndex, index));
			sb.append(StringPool.SPACE);

			index = endIndex;
			startIndex = endIndex;
		}

		sb.append(sql.substring(startIndex));

		return sb.toString();
	}

	private static Connection _wrapConnection(Connection connection) {
		return new ConnectionWrapper(connection) {

			@Override
			public Statement createStatement() throws SQLException {
				return _wrapStatement(this, super.createStatement());
			}

			@Override
			public Statement createStatement(
					int resultSetType, int resultSetConcurrency)
				throws SQLException {

				_checkResultSetConcurrency(
					resultSetConcurrency, "Statement with an updatable result set");

				return _wrapStatement(
					this,
					super.createStatement(resultSetType, resultSetConcurrency));
			}

			@Override
			public Statement createStatement(
					int resultSetType, int resultSetConcurrency,
					int resultSetHoldability)
				throws SQLException {

				_checkResultSetConcurrency(
					resultSetConcurrency, "Statement with an updatable result set");

				return _wrapStatement(
					this,
					super.createStatement(
						resultSetType, resultSetConcurrency,
						resultSetHoldability));
			}

			@Override
			public CallableStatement prepareCall(String sql)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public CallableStatement prepareCall(
					String sql, int resultSetType, int resultSetConcurrency)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public CallableStatement prepareCall(
					String sql, int resultSetType, int resultSetConcurrency,
					int resultSetHoldability)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public PreparedStatement prepareStatement(String sql)
				throws SQLException {

				return _wrapPreparedStatement(
					this, super.prepareStatement(sql), sql);
			}

			@Override
			public PreparedStatement prepareStatement(
					String sql, int autoGeneratedKeys)
				throws SQLException {

				return _wrapPreparedStatement(
					this, super.prepareStatement(sql, autoGeneratedKeys), sql);
			}

			@Override
			public PreparedStatement prepareStatement(
					String sql, int resultSetType, int resultSetConcurrency)
				throws SQLException {

				_checkResultSetConcurrency(resultSetConcurrency, sql);

				return _wrapPreparedStatement(
					this,
					super.prepareStatement(
						sql, resultSetType, resultSetConcurrency),
					sql);
			}

			@Override
			public PreparedStatement prepareStatement(
					String sql, int resultSetType, int resultSetConcurrency,
					int resultSetHoldability)
				throws SQLException {

				_checkResultSetConcurrency(resultSetConcurrency, sql);

				return _wrapPreparedStatement(
					this,
					super.prepareStatement(
						sql, resultSetType, resultSetConcurrency,
						resultSetHoldability),
					sql);
			}

			@Override
			public PreparedStatement prepareStatement(
					String sql, int[] columnIndexes)
				throws SQLException {

				return _wrapPreparedStatement(
					this, super.prepareStatement(sql, columnIndexes), sql);
			}

			@Override
			public PreparedStatement prepareStatement(
					String sql, String[] columnNames)
				throws SQLException {

				return _wrapPreparedStatement(
					this, super.prepareStatement(sql, columnNames), sql);
			}

		};
	}

	private static PreparedStatement _wrapPreparedStatement(
		Connection connection, PreparedStatement preparedStatement,
		String sql) {

		return new PreparedStatementWrapper(preparedStatement) {

			@Override
			public void addBatch() throws SQLException {
				_batchSize++;

				super.addBatch();
			}

			@Override
			public void addBatch(String sql) throws SQLException {
				throw _reject(sql);
			}

			@Override
			public void clearBatch() throws SQLException {
				_batchSize = 0;

				super.clearBatch();
			}

			@Override
			public boolean execute() throws SQLException {
				if (!_isSelect(sql)) {
					throw _reject(sql);
				}

				return super.execute();
			}

			@Override
			public boolean execute(String sql) throws SQLException {
				throw _reject(sql);
			}

			@Override
			public boolean execute(String sql, int autoGeneratedKeys)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public boolean execute(String sql, int[] columnIndexes)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public boolean execute(String sql, String[] columnNames)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public int[] executeBatch() throws SQLException {
				if (_batchSize == 0) {
					return new int[0];
				}

				throw _reject(sql);
			}

			@Override
			public long[] executeLargeBatch() throws SQLException {
				if (_batchSize == 0) {
					return new long[0];
				}

				throw _reject(sql);
			}

			@Override
			public long executeLargeUpdate() throws SQLException {
				throw _reject(sql);
			}

			@Override
			public long executeLargeUpdate(String sql) throws SQLException {
				throw _reject(sql);
			}

			@Override
			public long executeLargeUpdate(String sql, int autoGeneratedKeys)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public long executeLargeUpdate(String sql, int[] columnIndexes)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public long executeLargeUpdate(String sql, String[] columnNames)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public ResultSet executeQuery() throws SQLException {
				if (!_isSelect(sql)) {
					throw _reject(sql);
				}

				return super.executeQuery();
			}

			@Override
			public ResultSet executeQuery(String sql) throws SQLException {
				throw _reject(sql);
			}

			@Override
			public int executeUpdate() throws SQLException {
				throw _reject(sql);
			}

			@Override
			public int executeUpdate(String sql) throws SQLException {
				throw _reject(sql);
			}

			@Override
			public int executeUpdate(String sql, int autoGeneratedKeys)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public int executeUpdate(String sql, int[] columnIndexes)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public int executeUpdate(String sql, String[] columnNames)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public Connection getConnection() {
				return connection;
			}

			@Override
			public String toString() {
				return preparedStatement.toString();
			}

			private int _batchSize;

		};
	}

	private static Statement _wrapStatement(
		Connection connection, Statement statement) {

		List<String> batchSQLs = new ArrayList<>();

		return new StatementWrapper(statement) {

			@Override
			public void addBatch(String sql) throws SQLException {
				batchSQLs.add(sql);

				super.addBatch(sql);
			}

			@Override
			public void clearBatch() throws SQLException {
				batchSQLs.clear();

				super.clearBatch();
			}

			@Override
			public boolean execute(String sql) throws SQLException {
				if (!_isSelect(sql)) {
					throw _reject(sql);
				}

				return super.execute(sql);
			}

			@Override
			public boolean execute(String sql, int autoGeneratedKeys)
				throws SQLException {

				if (!_isSelect(sql)) {
					throw _reject(sql);
				}

				return super.execute(sql, autoGeneratedKeys);
			}

			@Override
			public boolean execute(String sql, int[] columnIndexes)
				throws SQLException {

				if (!_isSelect(sql)) {
					throw _reject(sql);
				}

				return super.execute(sql, columnIndexes);
			}

			@Override
			public boolean execute(String sql, String[] columnNames)
				throws SQLException {

				if (!_isSelect(sql)) {
					throw _reject(sql);
				}

				return super.execute(sql, columnNames);
			}

			@Override
			public int[] executeBatch() throws SQLException {
				if (batchSQLs.isEmpty()) {
					return new int[0];
				}

				throw _reject(StringUtil.merge(batchSQLs, ";\n"));
			}

			@Override
			public long[] executeLargeBatch() throws SQLException {
				if (batchSQLs.isEmpty()) {
					return new long[0];
				}

				throw _reject(StringUtil.merge(batchSQLs, ";\n"));
			}

			@Override
			public long executeLargeUpdate(String sql) throws SQLException {
				throw _reject(sql);
			}

			@Override
			public long executeLargeUpdate(String sql, int autoGeneratedKeys)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public long executeLargeUpdate(String sql, int[] columnIndexes)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public long executeLargeUpdate(String sql, String[] columnNames)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public ResultSet executeQuery(String sql) throws SQLException {
				if (!_isSelect(sql)) {
					throw _reject(sql);
				}

				return super.executeQuery(sql);
			}

			@Override
			public int executeUpdate(String sql) throws SQLException {
				throw _reject(sql);
			}

			@Override
			public int executeUpdate(String sql, int autoGeneratedKeys)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public int executeUpdate(String sql, int[] columnIndexes)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public int executeUpdate(String sql, String[] columnNames)
				throws SQLException {

				throw _reject(sql);
			}

			@Override
			public Connection getConnection() {
				return connection;
			}

			@Override
			public String toString() {
				return statement.toString();
			}

		};
	}

	private static final String[] _INFRASTRUCTURE_CLASS_NAME_PREFIXES = {
		"com.liferay.portal.dao.db.", "com.liferay.portal.dao.jdbc.",
		"com.liferay.portal.dao.orm.", "com.liferay.portal.db.partition.",
		"com.liferay.portal.kernel.dao.",
		"com.liferay.portal.kernel.service.persistence.",
		"com.liferay.portal.spring.", "com.zaxxer.", "java.", "jdk.",
		"org.hibernate.", "org.springframework.", "sun."
	};

	private static final Pattern _intoPattern = Pattern.compile("\\binto\\b");
	private static final Log _log = LogFactoryUtil.getLog(
		ReadOnlyDataSourceUtil.class);
	private static final Map<String, UpgradeSQLRecorder.FailedSQL>
		_rejectedSQLs = new LinkedHashMap<>();
	private static final Pattern _selectPattern = Pattern.compile(
		"[\\s(]*select\\b");

}