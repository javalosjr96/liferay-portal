/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.upgrade.v7_4_x.util;

import com.liferay.portal.kernel.upgrade.DescribableUpgradeStep;
import com.liferay.portal.kernel.upgrade.UpgradeProcess;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import java.util.List;
import java.util.Map;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;

/**
 * @author Jorge Avalos
 */
public class RememberMeTokenTableTest {

	@ClassRule
	@Rule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Test
	public void testCreate() throws Exception {
		UpgradeProcess upgradeProcess = RememberMeTokenTable.create();

		Class<?> clazz = upgradeProcess.getClass();

		Assert.assertEquals(
			RememberMeTokenTable.class.getMethod("create"),
			clazz.getEnclosingMethod());

		DescribableUpgradeStep describableUpgradeStep =
			(DescribableUpgradeStep)upgradeProcess;

		List<Map<String, Object>> operations =
			describableUpgradeStep.getOperations();

		Map<String, Object> operation = operations.get(0);

		Assert.assertEquals(Boolean.TRUE, operation.get("ifNotExists"));
		Assert.assertEquals("createTable", operation.get("op"));

		String sql = (String)operation.get("sql");

		Assert.assertTrue(sql.startsWith("create table RememberMeToken ("));

		Assert.assertEquals("RememberMeToken", operation.get("tableName"));
		Assert.assertEquals(operations.toString(), 1, operations.size());

		StackTraceElement stackTraceElement =
			upgradeProcess.getSourceStackTraceElement();

		Assert.assertEquals(
			RememberMeTokenTableTest.class.getName(),
			stackTraceElement.getClassName());
		Assert.assertEquals("testCreate", stackTraceElement.getMethodName());
	}

}