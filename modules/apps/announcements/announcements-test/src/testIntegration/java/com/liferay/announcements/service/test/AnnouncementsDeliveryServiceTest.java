/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.announcements.service.test;

import com.liferay.announcements.kernel.model.AnnouncementsDelivery;
import com.liferay.announcements.kernel.service.AnnouncementsDeliveryLocalService;
import com.liferay.announcements.kernel.service.AnnouncementsDeliveryService;
import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.model.ResourceConstants;
import com.liferay.portal.kernel.model.Role;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.role.RoleConstants;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.RoleLocalService;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.service.UserService;
import com.liferay.portal.kernel.test.TestInfo;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.util.CompanyTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.RoleTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.PortletKeys;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import java.util.Collections;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author Jorge Avalos
 */
@RunWith(Arquillian.class)
public class AnnouncementsDeliveryServiceTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Test
	@TestInfo("LPD-121399")
	public void testUpdateDelivery() throws Exception {
		Role role = _addRole();

		User user1 = UserTestUtil.addUser();

		_userLocalService.addRoleUser(role.getRoleId(), user1.getUserId());

		User user2 = UserTestUtil.addUser();

		UserTestUtil.setUser(user1);

		try {
			_assertUpdateDeliveryThrows(user2.getUserId());

			UserTestUtil.setUser(user2);

			AnnouncementsDelivery announcementsDelivery =
				_announcementsDeliveryService.updateDelivery(
					user2.getUserId(), RandomTestUtil.randomString(), true,
					true);

			Assert.assertTrue(announcementsDelivery.isEmail());
			Assert.assertTrue(announcementsDelivery.isSms());
		}
		finally {
			UserTestUtil.setUser(TestPropsValues.getUser());
		}

		_roleLocalService.deleteRole(role);

		_userLocalService.deleteUser(user1);
		_userLocalService.deleteUser(user2);
	}

	@Test
	@TestInfo("LPD-121399")
	public void testUpdateDeliveryWithCreatedUser() throws Exception {
		Role role = _addRole();

		User user1 = UserTestUtil.addUser();

		_userLocalService.addRoleUser(role.getRoleId(), user1.getUserId());

		AnnouncementsDelivery announcementsDelivery =
			_announcementsDeliveryLocalService.createAnnouncementsDelivery(
				RandomTestUtil.randomLong());

		announcementsDelivery.setType(RandomTestUtil.randomString());
		announcementsDelivery.setEmail(true);
		announcementsDelivery.setSms(true);

		UserTestUtil.setUser(user1);

		User user2 = null;

		try {
			user2 = _userService.addUserWithWorkflow(
				TestPropsValues.getCompanyId(), true, null, null, true, null,
				RandomTestUtil.randomString() + "@liferay.com",
				LocaleUtil.getDefault(), RandomTestUtil.randomString(),
				RandomTestUtil.randomString(), RandomTestUtil.randomString(), 0,
				0, true, 1, 1, 1970, RandomTestUtil.randomString(), null, null,
				null, null, Collections.emptyList(), Collections.emptyList(),
				Collections.emptyList(), Collections.emptyList(),
				Collections.singletonList(announcementsDelivery), false,
				ServiceContextTestUtil.getServiceContext());
		}
		finally {
			UserTestUtil.setUser(TestPropsValues.getUser());
		}

		AnnouncementsDelivery userAnnouncementsDelivery =
			_announcementsDeliveryLocalService.getUserDelivery(
				user2.getUserId(), announcementsDelivery.getType());

		Assert.assertTrue(userAnnouncementsDelivery.isEmail());
		Assert.assertTrue(userAnnouncementsDelivery.isSms());

		_roleLocalService.deleteRole(role);

		_userLocalService.deleteUser(user1);
		_userLocalService.deleteUser(user2);
	}

	@Test
	@TestInfo("LPD-121399")
	public void testUpdateDeliveryWithUserOfAnotherCompany() throws Exception {
		Company company = CompanyTestUtil.addCompany();

		User user1 = UserTestUtil.addCompanyAdminUser(company);

		User user2 = UserTestUtil.addUser();

		UserTestUtil.setUser(user1);

		try {
			_assertUpdateDeliveryThrows(user2.getUserId());
		}
		finally {
			UserTestUtil.setUser(TestPropsValues.getUser());
		}

		_companyLocalService.deleteCompany(company);

		_userLocalService.deleteUser(user2);
	}

	private Role _addRole() throws Exception {
		return RoleTestUtil.addRole(
			RandomTestUtil.randomString(), RoleConstants.TYPE_REGULAR,
			PortletKeys.PORTAL, ResourceConstants.SCOPE_COMPANY,
			String.valueOf(TestPropsValues.getCompanyId()),
			ActionKeys.ADD_USER);
	}

	private void _assertUpdateDeliveryThrows(long userId) throws Exception {
		PrincipalException.MustHavePermission mustHavePermission =
			Assert.assertThrows(
				PrincipalException.MustHavePermission.class,
				() -> _announcementsDeliveryService.updateDelivery(
					userId, RandomTestUtil.randomString(), true, true));

		Assert.assertEquals(
			User.class.getName(), mustHavePermission.resourceName);
		Assert.assertEquals(userId, mustHavePermission.resourceId);
		Assert.assertArrayEquals(
			new String[] {ActionKeys.UPDATE}, mustHavePermission.actionId);
	}

	@Inject
	private AnnouncementsDeliveryLocalService
		_announcementsDeliveryLocalService;

	@Inject
	private AnnouncementsDeliveryService _announcementsDeliveryService;

	@Inject
	private CompanyLocalService _companyLocalService;

	@Inject
	private RoleLocalService _roleLocalService;

	@Inject
	private UserLocalService _userLocalService;

	@Inject
	private UserService _userService;

}