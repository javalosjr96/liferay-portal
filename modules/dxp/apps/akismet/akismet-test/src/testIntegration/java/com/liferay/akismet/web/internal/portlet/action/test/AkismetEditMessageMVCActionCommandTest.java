/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.akismet.web.internal.portlet.action.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.layout.test.util.LayoutTestUtil;
import com.liferay.message.boards.constants.MBCategoryConstants;
import com.liferay.message.boards.constants.MBPortletKeys;
import com.liferay.message.boards.model.MBMessage;
import com.liferay.message.boards.service.MBMessageLocalService;
import com.liferay.portal.configuration.test.util.ConfigurationTemporarySwapper;
import com.liferay.portal.kernel.feature.flag.FeatureFlagManagerUtil;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.GroupConstants;
import com.liferay.portal.kernel.model.Layout;
import com.liferay.portal.kernel.model.LayoutTypePortlet;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.role.RoleConstants;
import com.liferay.portal.kernel.module.service.Snapshot;
import com.liferay.portal.kernel.portlet.PortletConfigFactoryUtil;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCActionCommand;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.PermissionThreadLocal;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.PortletLocalService;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionRequest;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionResponse;
import com.liferay.portal.kernel.test.portlet.MockPortletSession;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.util.CompanyTestUtil;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.Constants;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;
import com.liferay.portal.kernel.util.JavaConstants;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import jakarta.portlet.PortletException;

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
public class AkismetEditMessageMVCActionCommandTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Test
	public void testProcessAction() throws Exception {
		try (ConfigurationTemporarySwapper configurationTemporarySwapper =
				new ConfigurationTemporarySwapper(
					"com.liferay.akismet.internal.configuration." +
						"AkismetServiceConfiguration",
					HashMapDictionaryBuilder.<String, Object>put(
						"akismetApiKey", RandomTestUtil.randomString()
					).put(
						"messageBoardsEnabled", false
					).build())) {

			Assert.assertTrue(
				FeatureFlagManagerUtil.isEnabled(
					TestPropsValues.getCompanyId(), "LPD-40706"));

			MVCActionCommand mvcActionCommand = _getMVCActionCommand();

			Group group = GroupTestUtil.addGroup();

			User user = UserTestUtil.addGroupUser(
				group, RoleConstants.SITE_ADMINISTRATOR);

			// Message in the scope group

			MBMessage message = _addMessage(group);

			_processAction(
				group, message.getMessageId(), mvcActionCommand, user);

			_assertStatus(message, WorkflowConstants.STATUS_DENIED);

			// Message in a child group without permission

			Group childGroup = GroupTestUtil.addGroup(group.getGroupId());

			message = _addMessage(childGroup);

			_assertProcessActionFails(group, message, mvcActionCommand, user);

			// Message in a child group with permission

			_userLocalService.addGroupUser(
				childGroup.getGroupId(), user.getUserId());

			UserTestUtil.addUserGroupRole(
				user.getUserId(), childGroup.getGroupId(),
				RoleConstants.SITE_ADMINISTRATOR);

			_processAction(
				group, message.getMessageId(), mvcActionCommand, user);

			_assertStatus(message, WorkflowConstants.STATUS_DENIED);

			// Message in another group

			_assertProcessActionFails(
				group, _addMessage(GroupTestUtil.addGroup()), mvcActionCommand,
				user);

			// Message in another company

			Company otherCompany = CompanyTestUtil.addCompany();

			try {
				User adminUser = UserTestUtil.getAdminUser(
					otherCompany.getCompanyId());

				message = _addMessage(
					GroupTestUtil.addGroup(
						otherCompany.getCompanyId(), adminUser.getUserId(),
						GroupConstants.DEFAULT_PARENT_GROUP_ID),
					adminUser.getUserId());

				_assertProcessActionFails(
					group, message, mvcActionCommand, user);
			}
			finally {
				_companyLocalService.deleteCompany(otherCompany);
			}

			// Message in the scope group from the company group

			Company company = _companyLocalService.getCompany(
				group.getCompanyId());

			message = _addMessage(group);

			_processAction(
				company.getGroup(), message.getMessageId(), mvcActionCommand,
				user);

			_assertStatus(message, WorkflowConstants.STATUS_DENIED);
		}
	}

	private MBMessage _addMessage(Group group) throws Exception {
		return _addMessage(group, TestPropsValues.getUserId());
	}

	private MBMessage _addMessage(Group group, long userId) throws Exception {
		return _mbMessageLocalService.addMessage(
			userId, RandomTestUtil.randomString(), group.getGroupId(),
			MBCategoryConstants.DEFAULT_PARENT_CATEGORY_ID,
			RandomTestUtil.randomString(), RandomTestUtil.randomString(),
			"html", Collections.emptyList(), false, 0, false,
			ServiceContextTestUtil.getServiceContext(
				group.getGroupId(), userId));
	}

	private void _assertProcessActionFails(
			Group group, MBMessage message, MVCActionCommand mvcActionCommand,
			User user)
		throws Exception {

		try {
			_processAction(
				group, message.getMessageId(), mvcActionCommand, user);

			Assert.fail();
		}
		catch (PortletException portletException) {
			Assert.assertTrue(
				portletException.getCause() instanceof PrincipalException);
		}

		_assertStatus(message, WorkflowConstants.STATUS_APPROVED);
	}

	private void _assertStatus(MBMessage message, int status) throws Exception {
		message = _mbMessageLocalService.getMessage(message.getMessageId());

		Assert.assertEquals(status, message.getStatus());
	}

	private MVCActionCommand _getMVCActionCommand() throws Exception {
		for (int i = 0; i < 100; i++) {
			MVCActionCommand mvcActionCommand = _mvcActionCommandSnapshot.get();

			if (mvcActionCommand != null) {
				return mvcActionCommand;
			}

			Thread.sleep(100);
		}

		throw new IllegalStateException();
	}

	private ThemeDisplay _getThemeDisplay(Group group, Layout layout, User user)
		throws Exception {

		ThemeDisplay themeDisplay = new ThemeDisplay();

		themeDisplay.setCompany(
			_companyLocalService.getCompany(layout.getCompanyId()));
		themeDisplay.setLayout(layout);
		themeDisplay.setLayoutSet(layout.getLayoutSet());
		themeDisplay.setLayoutTypePortlet(
			(LayoutTypePortlet)layout.getLayoutType());
		themeDisplay.setPermissionChecker(
			PermissionThreadLocal.getPermissionChecker());
		themeDisplay.setPlid(layout.getPlid());
		themeDisplay.setScopeGroupId(group.getGroupId());
		themeDisplay.setSiteGroupId(layout.getGroupId());
		themeDisplay.setUser(user);

		return themeDisplay;
	}

	private void _processAction(
			Group group, long messageId, MVCActionCommand mvcActionCommand,
			User user)
		throws Exception {

		UserTestUtil.setUser(user);

		MockLiferayPortletActionRequest mockLiferayPortletActionRequest =
			new MockLiferayPortletActionRequest();

		mockLiferayPortletActionRequest.setAttribute(
			JavaConstants.JAKARTA_PORTLET_CONFIG,
			PortletConfigFactoryUtil.create(
				_portletLocalService.getPortletById(
					MBPortletKeys.MESSAGE_BOARDS_ADMIN),
				null));
		mockLiferayPortletActionRequest.setAttribute(
			WebKeys.PORTLET_ID, MBPortletKeys.MESSAGE_BOARDS_ADMIN);
		mockLiferayPortletActionRequest.setAttribute(
			WebKeys.THEME_DISPLAY,
			_getThemeDisplay(
				group,
				LayoutTestUtil.addTypePortletLayout(
					TestPropsValues.getGroupId()),
				user));
		mockLiferayPortletActionRequest.setParameter(
			Constants.CMD, "updateStatus");
		mockLiferayPortletActionRequest.setParameter(
			"messageId", String.valueOf(messageId));
		mockLiferayPortletActionRequest.setParameter("spam", "true");
		mockLiferayPortletActionRequest.setPortletSession(
			new MockPortletSession());

		mvcActionCommand.processAction(
			mockLiferayPortletActionRequest,
			new MockLiferayPortletActionResponse());
	}

	private static final Snapshot<MVCActionCommand> _mvcActionCommandSnapshot =
		new Snapshot<>(
			AkismetEditMessageMVCActionCommandTest.class,
			MVCActionCommand.class,
			"(component.name=com.liferay.akismet.web.internal.portlet.action." +
				"AkismetEditMessageMVCActionCommand)",
			true);

	@Inject
	private CompanyLocalService _companyLocalService;

	@Inject
	private MBMessageLocalService _mbMessageLocalService;

	@Inject
	private PortletLocalService _portletLocalService;

	@Inject
	private UserLocalService _userLocalService;

}