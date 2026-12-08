/**
 * SPDX-FileCopyrightText: (c) 2025 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.commerce.tax.internal.upgrade.v1_3_0;

import com.liferay.portal.kernel.upgrade.BaseDescribableUpgradeProcess;
import com.liferay.portal.kernel.upgrade.UpgradeProcess;
import com.liferay.portal.kernel.util.HashMapBuilder;

import java.util.Collections;

/**
 * @author Brian Wing Shun Chan
 * @generated
 * @see com.liferay.portal.tools.upgrade.table.builder.UpgradeTableBuilder
 */
public class CommerceTaxCategoryMappingTable {

	public static UpgradeProcess create() {
		return new BaseDescribableUpgradeProcess(
			Collections.singletonList(
				HashMapBuilder.<String, Object>put(
					"ifNotExists", true
				).put(
					"op", "createTable"
				).put(
					"sql", _TABLE_SQL_CREATE
				).put(
					"tableName", _TABLE_NAME
				).build())) {

			@Override
			protected void doUpgrade() throws Exception {
				if (!hasTable(_TABLE_NAME)) {
					runSQL(_TABLE_SQL_CREATE);
				}
			}

		};
	}

	private static final String _TABLE_NAME = "CommerceTaxCategoryMapping";

	private static final String _TABLE_SQL_CREATE =
		"create table CommerceTaxCategoryMapping (mvccVersion LONG default 0 not null,uuid_ VARCHAR(75) null,externalReferenceCode VARCHAR(75) null,commerceTaxCategoryMappingId LONG not null primary key,groupId LONG,companyId LONG,userId LONG,userName VARCHAR(75) null,createDate DATE null,modifiedDate DATE null,commerceTaxMethodId LONG,CPTaxCategoryId LONG)";

}