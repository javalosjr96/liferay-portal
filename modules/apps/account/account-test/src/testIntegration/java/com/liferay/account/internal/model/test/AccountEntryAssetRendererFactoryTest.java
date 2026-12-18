/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.account.internal.model.test;

import com.liferay.account.model.AccountEntry;
import com.liferay.account.service.test.util.AccountEntryArgs;
import com.liferay.account.service.test.util.AccountEntryTestUtil;
import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.asset.kernel.model.AssetRendererFactory;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.portal.kernel.security.permission.PermissionCheckerFactoryUtil;
import com.liferay.portal.kernel.test.TestInfo;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author Jorge Avalos
 */
@RunWith(Arquillian.class)
public class AccountEntryAssetRendererFactoryTest {

	@ClassRule
	@Rule
	public static final LiferayIntegrationTestRule liferayIntegrationTestRule =
		new LiferayIntegrationTestRule();

	@Test
	@TestInfo("LPD-120789")
	public void testHasPermission() throws Exception {
		User member = UserTestUtil.addUser();
		User owner = UserTestUtil.addUser();

		AccountEntry accountEntry = AccountEntryTestUtil.addAccountEntry(
			AccountEntryArgs.withOwner(owner),
			AccountEntryArgs.withUsers(member));

		PermissionChecker permissionChecker =
			PermissionCheckerFactoryUtil.create(member);

		Assert.assertTrue(
			_assetRendererFactory.hasPermission(
				permissionChecker, accountEntry.getAccountEntryId(),
				ActionKeys.VIEW));

		permissionChecker = PermissionCheckerFactoryUtil.create(owner);

		Assert.assertTrue(
			_assetRendererFactory.hasPermission(
				permissionChecker, accountEntry.getAccountEntryId(),
				ActionKeys.VIEW));

		permissionChecker = PermissionCheckerFactoryUtil.create(
			UserTestUtil.addUser());

		Assert.assertFalse(
			_assetRendererFactory.hasPermission(
				permissionChecker, accountEntry.getAccountEntryId(),
				ActionKeys.UPDATE));
		Assert.assertFalse(
			_assetRendererFactory.hasPermission(
				permissionChecker, accountEntry.getAccountEntryId(),
				ActionKeys.VIEW));
	}

	@Inject(
		filter = "component.name=com.liferay.account.internal.model.AccountEntryAssetRendererFactory"
	)
	private AssetRendererFactory<?> _assetRendererFactory;

}