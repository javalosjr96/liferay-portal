/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.counter.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.counter.kernel.service.CounterLocalService;
import com.liferay.portal.kernel.cache.CacheRegistryUtil;
import com.liferay.portal.kernel.dao.jdbc.DataAccess;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.upgrade.util.UpgradeProcessUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author Jorge Avalos
 */
@RunWith(Arquillian.class)
public class CounterLocalServiceDescribeTest {

	@ClassRule
	@Rule
	public static final LiferayIntegrationTestRule liferayIntegrationTestRule =
		new LiferayIntegrationTestRule();

	@Test
	public void testIncrement() throws Exception {
		String name = RandomTestUtil.randomString();

		boolean describe = UpgradeProcessUtil.isDescribe();

		try {
			UpgradeProcessUtil.setDescribe(true);

			long id1 = _counterLocalService.increment(name);

			CacheRegistryUtil.clear();

			long id2 = _counterLocalService.increment(name, 5);

			Assert.assertEquals(id1 + 5, id2);
			Assert.assertEquals(id2, _counterLocalService.getCurrentId(name));
		}
		finally {
			UpgradeProcessUtil.setDescribe(describe);

			CacheRegistryUtil.clear();
		}

		try (Connection connection = DataAccess.getConnection();
			PreparedStatement preparedStatement = connection.prepareStatement(
				"select count(*) from Counter where name = ?")) {

			preparedStatement.setString(1, name);

			try (ResultSet resultSet = preparedStatement.executeQuery()) {
				resultSet.next();

				Assert.assertEquals(0, resultSet.getInt(1));
			}
		}
	}

	@Inject
	private CounterLocalService _counterLocalService;

}
