/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.akismet.web.internal.portlet.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.layout.test.util.LayoutTestUtil;
import com.liferay.message.boards.constants.MBCategoryConstants;
import com.liferay.message.boards.model.MBMessage;
import com.liferay.message.boards.service.MBMessageLocalService;
import com.liferay.portal.configuration.test.util.ConfigurationTemporarySwapper;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Layout;
import com.liferay.portal.kernel.model.LayoutTypePortlet;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.role.RoleConstants;
import com.liferay.portal.kernel.module.service.Snapshot;
import com.liferay.portal.kernel.portlet.PortletConfigFactoryUtil;
import com.liferay.portal.kernel.security.permission.PermissionThreadLocal;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.PortletLocalService;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionRequest;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionResponse;
import com.liferay.portal.kernel.test.portlet.MockPortletSession;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;
import com.liferay.portal.kernel.util.JavaConstants;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import jakarta.portlet.ActionRequest;
import jakarta.portlet.Portlet;

import java.util.Collections;
import java.util.HashMap;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author Jorge Avalos
 */
@RunWith(Arquillian.class)
public class ModerationPortletTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Test
	public void testMarkNotSpamMBMessages() throws Exception {
		try (ConfigurationTemporarySwapper configurationTemporarySwapper =
				new ConfigurationTemporarySwapper(
					"com.liferay.akismet.internal.configuration." +
						"AkismetServiceConfiguration",
					HashMapDictionaryBuilder.<String, Object>put(
						"akismetApiKey", RandomTestUtil.randomString()
					).put(
						"messageBoardsEnabled", false
					).build())) {

			Portlet portlet = _getPortlet();

			Group group = GroupTestUtil.addGroup();

			User user = UserTestUtil.addGroupUser(
				group, RoleConstants.SITE_ADMINISTRATOR);

			// Message in the scope group

			MBMessage message = _addDeniedMessage(group);

			_processAction(group, portlet, user, message);

			_assertStatus(message, WorkflowConstants.STATUS_APPROVED);

			// Messages in the scope group and in another group

			message = _addDeniedMessage(group);

			MBMessage otherMessage = _addDeniedMessage(
				GroupTestUtil.addGroup());

			_processAction(group, portlet, user, message, otherMessage);

			_assertStatus(message, WorkflowConstants.STATUS_DENIED);
			_assertStatus(otherMessage, WorkflowConstants.STATUS_DENIED);
		}
	}

	private MBMessage _addDeniedMessage(Group group) throws Exception {
		MBMessage message = _mbMessageLocalService.addMessage(
			TestPropsValues.getUserId(), RandomTestUtil.randomString(),
			group.getGroupId(), MBCategoryConstants.DEFAULT_PARENT_CATEGORY_ID,
			RandomTestUtil.randomString(), RandomTestUtil.randomString(),
			"html", Collections.emptyList(), false, 0, false,
			ServiceContextTestUtil.getServiceContext(
				group.getGroupId(), TestPropsValues.getUserId()));

		return _mbMessageLocalService.updateStatus(
			TestPropsValues.getUserId(), message.getMessageId(),
			WorkflowConstants.STATUS_DENIED,
			ServiceContextTestUtil.getServiceContext(
				group.getGroupId(), TestPropsValues.getUserId()),
			new HashMap<>());
	}

	private void _assertStatus(MBMessage message, int status) throws Exception {
		message = _mbMessageLocalService.getMessage(message.getMessageId());

		Assert.assertEquals(status, message.getStatus());
	}

	private Portlet _getPortlet() throws Exception {
		for (int i = 0; i < 100; i++) {
			Portlet portlet = _portletSnapshot.get();

			if (portlet != null) {
				return portlet;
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
			Group group, Portlet portlet, User user, MBMessage... messages)
		throws Exception {

		UserTestUtil.setUser(user);

		MockLiferayPortletActionRequest mockLiferayPortletActionRequest =
			new MockLiferayPortletActionRequest();

		mockLiferayPortletActionRequest.setAttribute(
			JavaConstants.JAKARTA_PORTLET_CONFIG,
			PortletConfigFactoryUtil.create(
				_portletLocalService.getPortletById(_PORTLET_NAME), null));
		mockLiferayPortletActionRequest.setAttribute(
			WebKeys.PORTLET_ID, _PORTLET_NAME);
		mockLiferayPortletActionRequest.setAttribute(
			WebKeys.THEME_DISPLAY,
			_getThemeDisplay(
				group,
				LayoutTestUtil.addTypePortletLayout(
					TestPropsValues.getGroupId()),
				user));
		mockLiferayPortletActionRequest.setParameter(
			ActionRequest.ACTION_NAME, "markNotSpamMBMessages");

		long[] messageIds = new long[messages.length];

		for (int i = 0; i < messages.length; i++) {
			MBMessage message = messages[i];

			messageIds[i] = message.getMessageId();
		}

		mockLiferayPortletActionRequest.setParameter(
			"notSpamMBMessageIds", StringUtil.merge(messageIds));
		mockLiferayPortletActionRequest.setPortletSession(
			new MockPortletSession());

		portlet.processAction(
			mockLiferayPortletActionRequest,
			new MockLiferayPortletActionResponse());
	}

	private static final String _PORTLET_NAME =
		"com_liferay_akismet_web_portlet_ModerationPortlet";

	private static final Snapshot<Portlet> _portletSnapshot = new Snapshot<>(
		ModerationPortletTest.class, Portlet.class,
		"(jakarta.portlet.name=" + _PORTLET_NAME + ")", true);

	@Inject
	private CompanyLocalService _companyLocalService;

	@Inject
	private MBMessageLocalService _mbMessageLocalService;

	@Inject
	private PortletLocalService _portletLocalService;

}