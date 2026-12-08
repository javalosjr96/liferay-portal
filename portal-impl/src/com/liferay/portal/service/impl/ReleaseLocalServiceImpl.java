/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.service.impl;

import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.dao.db.DBInspector;
import com.liferay.portal.kernel.dao.jdbc.DataAccess;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.exception.SystemException;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.model.Release;
import com.liferay.portal.kernel.model.ReleaseConstants;
import com.liferay.portal.kernel.upgrade.util.UpgradeProcessUtil;
import com.liferay.portal.kernel.util.ListUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.model.impl.ReleaseImpl;
import com.liferay.portal.model.impl.ReleaseModelImpl;
import com.liferay.portal.service.base.ReleaseLocalServiceBaseImpl;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Brian Wing Shun Chan
 */
public class ReleaseLocalServiceImpl extends ReleaseLocalServiceBaseImpl {

	@Override
	public Release addRelease(String servletContextName, int buildNumber) {
		Release release = null;

		if (servletContextName.equals(
				ReleaseConstants.DEFAULT_SERVLET_CONTEXT_NAME)) {

			release = releasePersistence.create(ReleaseConstants.DEFAULT_ID);
		}
		else {
			long releaseId = counterLocalService.increment();

			release = releasePersistence.create(releaseId);
		}

		Date date = new Date();

		release.setCreateDate(date);
		release.setModifiedDate(date);

		release.setServletContextName(servletContextName);
		release.setBuildNumber(buildNumber);

		if (servletContextName.equals(
				ReleaseConstants.DEFAULT_SERVLET_CONTEXT_NAME)) {

			release.setTestString(ReleaseConstants.TEST_STRING);
		}

		return releasePersistence.update(release);
	}

	@Override
	public Release addRelease(String servletContextName, String schemaVersion) {
		Release release = null;

		if (servletContextName.equals(
				ReleaseConstants.DEFAULT_SERVLET_CONTEXT_NAME)) {

			release = releasePersistence.create(ReleaseConstants.DEFAULT_ID);
		}
		else {
			long releaseId = counterLocalService.increment();

			release = releasePersistence.create(releaseId);
		}

		Date date = new Date();

		release.setCreateDate(date);
		release.setModifiedDate(date);

		release.setServletContextName(servletContextName);
		release.setSchemaVersion(schemaVersion);

		if (servletContextName.equals(
				ReleaseConstants.DEFAULT_SERVLET_CONTEXT_NAME)) {

			release.setTestString(ReleaseConstants.TEST_STRING);
		}

		return releasePersistence.update(release);
	}

	@Override
	public Release fetchRelease(String servletContextName) {
		if (Validator.isNull(servletContextName)) {
			throw new IllegalArgumentException("Servlet context name is null");
		}

		if (UpgradeProcessUtil.isDescribe()) {
			List<Release> releases = _getDescribeReleases(servletContextName);

			if (releases.isEmpty()) {
				return null;
			}

			return releases.get(0);
		}

		Release release = null;

		if (servletContextName.equals(
				ReleaseConstants.DEFAULT_SERVLET_CONTEXT_NAME)) {

			release = releasePersistence.fetchByPrimaryKey(
				ReleaseConstants.DEFAULT_ID);
		}
		else {
			release = releasePersistence.fetchByServletContextName(
				servletContextName);
		}

		return release;
	}

	@Override
	public List<Release> getReleases(int start, int end) {
		if (!UpgradeProcessUtil.isDescribe()) {
			return super.getReleases(start, end);
		}

		return ListUtil.subList(_getDescribeReleases(null), start, end);
	}

	@Override
	public Release updateRelease(
			long releaseId, String schemaVersion, int buildNumber,
			Date buildDate, boolean verified)
		throws PortalException {

		Release release = releasePersistence.findByPrimaryKey(releaseId);

		release.setModifiedDate(new Date());
		release.setSchemaVersion(schemaVersion);
		release.setBuildNumber(buildNumber);
		release.setBuildDate(buildDate);
		release.setVerified(verified);

		return releasePersistence.update(release);
	}

	@Override
	public Release updateRelease(
		String servletContextName, String schemaVersion,
		String previousSchemaVersion) {

		Release release = releaseLocalService.fetchRelease(servletContextName);

		if (release == null) {
			if (previousSchemaVersion.equals("0.0.0")) {
				release = releaseLocalService.addRelease(
					servletContextName, previousSchemaVersion);
			}
			else {
				throw new IllegalStateException(
					"Unable to update release because it does not exist");
			}
		}

		String currentSchemaVersion = release.getSchemaVersion();

		if (Validator.isNull(currentSchemaVersion)) {
			currentSchemaVersion = "0.0.0";
		}

		if (!previousSchemaVersion.equals(currentSchemaVersion)) {
			throw new IllegalStateException(
				StringBundler.concat(
					"Unable to update release because the previous schema ",
					"version ", previousSchemaVersion,
					" does not match the expected schema version ",
					currentSchemaVersion));
		}

		release.setSchemaVersion(schemaVersion);

		return releasePersistence.update(release);
	}

	private Map<String, Integer> _getDescribeColumns(Connection connection) {
		Map<String, Integer> columns = _describeColumns;

		if (columns != null) {
			return columns;
		}

		columns = new HashMap<>();

		DBInspector dbInspector = new DBInspector(connection);

		try {
			for (Map.Entry<String, Integer> entry :
					ReleaseModelImpl.TABLE_COLUMNS_MAP.entrySet()) {

				String columnName = entry.getKey();

				if (dbInspector.hasColumn(
						ReleaseModelImpl.TABLE_NAME, columnName)) {

					columns.put(columnName, entry.getValue());
				}
				else if (_log.isDebugEnabled()) {
					_log.debug(
						StringBundler.concat(
							"Unable to read column ", columnName, " because ",
							ReleaseModelImpl.TABLE_NAME, " does not have it"));
				}
			}
		}
		catch (Exception exception) {
			throw new SystemException(exception);
		}

		_describeColumns = columns;

		return columns;
	}

	private List<Release> _getDescribeReleases(String servletContextName) {
		try (Connection connection = DataAccess.getConnection()) {
			Map<String, Integer> columns = _getDescribeColumns(connection);

			if (columns.isEmpty()) {
				return new ArrayList<>();
			}

			StringBundler sb = new StringBundler(5);

			sb.append("select ");
			sb.append(StringUtil.merge(columns.keySet(), ", "));
			sb.append(" from ");
			sb.append(ReleaseModelImpl.TABLE_NAME);

			Object parameter = null;

			if (servletContextName != null) {
				if (servletContextName.equals(
						ReleaseConstants.DEFAULT_SERVLET_CONTEXT_NAME)) {

					sb.append(" where releaseId = ?");

					parameter = ReleaseConstants.DEFAULT_ID;
				}
				else {
					sb.append(" where lower(servletContextName) = ?");

					parameter = StringUtil.toLowerCase(servletContextName);
				}
			}

			try (PreparedStatement preparedStatement =
					connection.prepareStatement(sb.toString())) {

				if (parameter != null) {
					preparedStatement.setObject(1, parameter);
				}

				List<Release> releases = new ArrayList<>();

				try (ResultSet resultSet = preparedStatement.executeQuery()) {
					while (resultSet.next()) {
						releases.add(_toRelease(columns, resultSet));
					}
				}

				return releases;
			}
		}
		catch (SQLException sqlException) {
			throw new SystemException(sqlException);
		}
	}

	private Release _toRelease(
			Map<String, Integer> columns, ResultSet resultSet)
		throws SQLException {

		Release release = new ReleaseImpl();

		release.setState(ReleaseConstants.STATE_GOOD);

		Map<String, Object> attributes = new HashMap<>();

		for (Map.Entry<String, Integer> entry : columns.entrySet()) {
			String columnName = entry.getKey();

			Object value = null;

			int type = entry.getValue();

			if (type == Types.BIGINT) {
				value = resultSet.getLong(columnName);
			}
			else if (type == Types.BOOLEAN) {
				value = resultSet.getBoolean(columnName);
			}
			else if (type == Types.INTEGER) {
				value = resultSet.getInt(columnName);
			}
			else if (type == Types.TIMESTAMP) {
				value = resultSet.getTimestamp(columnName);
			}
			else {
				value = resultSet.getString(columnName);
			}

			if (columnName.equals("state_")) {
				columnName = "state";
			}

			attributes.put(columnName, value);
		}

		release.setModelAttributes(attributes);

		release.resetOriginalValues();
		release.setNew(false);

		return release;
	}

	private static final Log _log = LogFactoryUtil.getLog(
		ReleaseLocalServiceImpl.class);

	private volatile Map<String, Integer> _describeColumns;

}