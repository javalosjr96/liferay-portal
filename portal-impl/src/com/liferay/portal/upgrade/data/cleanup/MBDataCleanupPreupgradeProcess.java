/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.upgrade.data.cleanup;

import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.dao.db.DBInspector;
import com.liferay.portal.kernel.upgrade.data.cleanup.DataCleanupPreupgradeProcess;
import com.liferay.portal.kernel.upgrade.data.cleanup.FilterableAllTablesOrphanReferencesDataCleanupPreupgradeProcess;
import com.liferay.portal.kernel.upgrade.data.cleanup.TableOrphanReferencesDataCleanupPreupgradeProcess;

/**
 * @author Jorge Avalos
 */
public class MBDataCleanupPreupgradeProcess
	extends DataCleanupPreupgradeProcess {

	@Override
	protected void doUpgrade() throws Exception {
		DBInspector dbInspector = new DBInspector(connection);

		String mbMessageTableName = dbInspector.normalizeName("MBMessage");

		if (dbInspector.hasTable(mbMessageTableName)) {
			upgrade(
				new TableOrphanReferencesDataCleanupPreupgradeProcess(
					null,
					StringBundler.concat(
						"[$SOURCE_TABLE_ALIAS$].categoryId = -1 and not ",
						"exists (select 1 from ", mbMessageTableName, " where ",
						mbMessageTableName, ".",
						dbInspector.normalizeName("threadId"),
						" = [$SOURCE_TABLE_ALIAS$].threadId)"),
					"threadId", "MBThread", "threadId", "MBDiscussion"));
		}

		upgrade(
			new TableOrphanReferencesDataCleanupPreupgradeProcess(
				null, null, "threadId", "MBThreadFlag", "threadId",
				"MBThread"));
		upgrade(
			new FilterableAllTablesOrphanReferencesDataCleanupPreupgradeProcess(
				StringBundler.concat(
					"[$SOURCE_TABLE_ALIAS$].classNameId = (select classNameId ",
					"from ClassName_ where value = 'com.liferay.message.",
					"boards.model.MBDiscussion')"),
				new String[] {"classNameId"}, "classPK",
				new String[] {"discussionId"}, "MBDiscussion"));
		upgrade(
			new FilterableAllTablesOrphanReferencesDataCleanupPreupgradeProcess(
				StringBundler.concat(
					"[$SOURCE_TABLE_ALIAS$].classNameId = (select classNameId ",
					"from ClassName_ where value = 'com.liferay.message.",
					"boards.model.MBMessage')"),
				new String[] {"classNameId"}, "classPK",
				new String[] {"messageId"}, "MBMessage"));
		upgrade(
			new FilterableAllTablesOrphanReferencesDataCleanupPreupgradeProcess(
				StringBundler.concat(
					"[$SOURCE_TABLE_ALIAS$].classNameId = (select classNameId ",
					"from ClassName_ where value = 'com.liferay.message.",
					"boards.model.MBThread')"),
				new String[] {"classNameId"}, "classPK",
				new String[] {"threadId"}, "MBThread"));
		upgrade(
			new FilterableAllTablesOrphanReferencesDataCleanupPreupgradeProcess(
				StringBundler.concat(
					"[$SOURCE_TABLE_ALIAS$].classNameId = (select classNameId ",
					"from ClassName_ where value = 'com.liferay.message.",
					"boards.model.MBThreadFlag')"),
				new String[] {"classNameId"}, "classPK",
				new String[] {"threadFlagId"}, "MBThreadFlag"));
	}

}