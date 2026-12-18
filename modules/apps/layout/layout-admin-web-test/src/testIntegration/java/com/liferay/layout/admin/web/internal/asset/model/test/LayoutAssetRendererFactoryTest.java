/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.layout.admin.web.internal.asset.model.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.asset.kernel.model.AssetRendererFactory;
import com.liferay.layout.test.util.LayoutTestUtil;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Layout;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.portal.kernel.security.permission.PermissionCheckerFactoryUtil;
import com.liferay.portal.kernel.test.TestInfo;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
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
public class LayoutAssetRendererFactoryTest {

	@ClassRule
	@Rule
	public static final LiferayIntegrationTestRule liferayIntegrationTestRule =
		new LiferayIntegrationTestRule();

	@Test
	@TestInfo("LPD-120789")
	public void testHasPermission() throws Exception {
		_group = GroupTestUtil.addGroup();

		Layout privateLayout = LayoutTestUtil.addTypePortletLayout(
			_group.getGroupId(), true);

		PermissionChecker permissionChecker =
			PermissionCheckerFactoryUtil.create(
				UserTestUtil.addUser(_group.getGroupId()));

		Assert.assertTrue(
			_assetRendererFactory.hasPermission(
				permissionChecker, privateLayout.getPlid(), ActionKeys.VIEW));

		permissionChecker = PermissionCheckerFactoryUtil.create(
			UserTestUtil.addUser());

		Assert.assertFalse(
			_assetRendererFactory.hasPermission(
				permissionChecker, privateLayout.getPlid(), ActionKeys.UPDATE));
		Assert.assertFalse(
			_assetRendererFactory.hasPermission(
				permissionChecker, privateLayout.getPlid(), ActionKeys.VIEW));

		Layout publicLayout = LayoutTestUtil.addTypePortletLayout(
			_group.getGroupId(), false);

		Assert.assertTrue(
			_assetRendererFactory.hasPermission(
				permissionChecker, publicLayout.getPlid(), ActionKeys.VIEW));
	}

	@Inject(
		filter = "component.name=com.liferay.layout.admin.web.internal.asset.model.LayoutAssetRendererFactory"
	)
	private AssetRendererFactory<?> _assetRendererFactory;

	@DeleteAfterTestRun
	private Group _group;

}