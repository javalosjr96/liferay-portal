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

	private List<Release> _getDescribeReleases(String servletContextName) {
		try (Connection connection = DataAccess.getConnection()) {
			List<Object[]> tableColumns = _getDescribeTableColumns(
				connection);

			if (tableColumns.isEmpty()) {
				return new ArrayList<>();
			}

			StringBundler sb = new StringBundler((tableColumns.size() * 2) + 3);

			sb.append("select ");

			for (Object[] tableColumn : tableColumns) {
				if (sb.index() > 1) {
					sb.append(", ");
				}

				sb.append(tableColumn[0]);
			}

			sb.append(" from ");
			sb.append(ReleaseModelImpl.TABLE_NAME);

			if (servletContextName != null) {
				if (servletContextName.equals(
						ReleaseConstants.DEFAULT_SERVLET_CONTEXT_NAME)) {

					sb.append(" where releaseId = ?");
				}
				else {
					sb.append(" where lower(servletContextName) = ?");
				}
			}

			try (PreparedStatement preparedStatement =
					connection.prepareStatement(sb.toString())) {

				if (servletContextName != null) {
					if (servletContextName.equals(
							ReleaseConstants.DEFAULT_SERVLET_CONTEXT_NAME)) {

						preparedStatement.setLong(
							1, ReleaseConstants.DEFAULT_ID);
					}
					else {
						preparedStatement.setString(
							1, StringUtil.toLowerCase(servletContextName));
					}
				}

				List<Release> releases = new ArrayList<>();

				try (ResultSet resultSet = preparedStatement.executeQuery()) {
					while (resultSet.next()) {
						releases.add(_toRelease(resultSet, tableColumns));
					}
				}

				return releases;
			}
		}
		catch (SQLException sqlException) {
			throw new SystemException(sqlException);
		}
	}

	private List<Object[]> _getDescribeTableColumns(Connection connection) {
		List<Object[]> tableColumns = _describeTableColumns;

		if (tableColumns != null) {
			return tableColumns;
		}

		tableColumns = new ArrayList<>();

		DBInspector dbInspector = new DBInspector(connection);

		for (Object[] tableColumn : ReleaseModelImpl.TABLE_COLUMNS) {
			try {
				if (dbInspector.hasColumn(
						ReleaseModelImpl.TABLE_NAME, (String)tableColumn[0])) {

					tableColumns.add(tableColumn);
				}
				else if (_log.isDebugEnabled()) {
					_log.debug(
						StringBundler.concat(
							"Unable to read column ", tableColumn[0],
							" because ", ReleaseModelImpl.TABLE_NAME,
							" does not have it"));
				}
			}
			catch (Exception exception) {
				throw new SystemException(exception);
			}
		}

		_describeTableColumns = tableColumns;

		return tableColumns;
	}

	private Release _toRelease(ResultSet resultSet, List<Object[]> tableColumns)
		throws SQLException {

		Release release = new ReleaseImpl();

		release.setState(ReleaseConstants.STATE_GOOD);

		Map<String, Object> attributes = new HashMap<>();

		for (Object[] tableColumn : tableColumns) {
			String columnName = (String)tableColumn[0];

			Object value = null;

			int type = (Integer)tableColumn[1];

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

	private volatile List<Object[]> _describeTableColumns;

}