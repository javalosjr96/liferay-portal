/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.akismet.web.internal.portlet.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.layout.test.util.LayoutTestUtil;
import com.liferay.message.boards.constants.MBCategoryConstants;
import com.liferay.message.boards.exception.NoSuchMessageException;
import com.liferay.message.boards.model.MBMessage;
import com.liferay.message.boards.service.MBMessageLocalService;
import com.liferay.osgi.util.ServiceTrackerFactory;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.configuration.test.util.ConfigurationTemporarySwapper;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Layout;
import com.liferay.portal.kernel.model.LayoutTypePortlet;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.role.RoleConstants;
import com.liferay.portal.kernel.portlet.PortletConfigFactoryUtil;
import com.liferay.portal.kernel.portlet.bridges.mvc.constants.MVCRenderConstants;
import com.liferay.portal.kernel.security.auth.CompanyThreadLocal;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.PermissionThreadLocal;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.PortletLocalService;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.servlet.SessionErrors;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionRequest;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionResponse;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletRenderRequest;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletRenderResponse;
import com.liferay.portal.kernel.test.portlet.MockPortletSession;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.CompanyTestUtil;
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
import com.liferay.portal.test.rule.FeatureFlag;
import com.liferay.portal.test.rule.FeatureFlags;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;
import com.liferay.portlet.test.MockLiferayPortletContext;

import jakarta.portlet.ActionRequest;
import jakarta.portlet.Portlet;

import java.util.Collections;
import java.util.HashMap;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.osgi.framework.Bundle;
import org.osgi.framework.FrameworkUtil;
import org.osgi.util.tracker.ServiceTracker;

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

	@FeatureFlags(featureFlags = @FeatureFlag("LPD-40706"))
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

			Group group = GroupTestUtil.addGroup();

			User user = UserTestUtil.addGroupUser(
				group, RoleConstants.SITE_ADMINISTRATOR);

			MBMessage mbMessage = _addDeniedMessage(group);

			Portlet portlet = _getPortlet();

			// Message in the scope group

			MockLiferayPortletActionRequest mockLiferayPortletActionRequest =
				_processAction(group, portlet, user, mbMessage);

			Assert.assertTrue(
				SessionErrors.isEmpty(mockLiferayPortletActionRequest));

			_assertStatus(mbMessage, WorkflowConstants.STATUS_APPROVED);

			// Messages in the scope group and in another group

			Group otherGroup = GroupTestUtil.addGroup();

			_userLocalService.addGroupUser(
				otherGroup.getGroupId(), user.getUserId());

			UserTestUtil.addUserGroupRole(
				user.getUserId(), otherGroup.getGroupId(),
				RoleConstants.SITE_ADMINISTRATOR);

			mbMessage = _addDeniedMessage(group);

			MBMessage otherMBMessage = _addDeniedMessage(otherGroup);

			mockLiferayPortletActionRequest = _processAction(
				group, portlet, user, mbMessage, otherMBMessage);

			Assert.assertTrue(
				SessionErrors.contains(
					mockLiferayPortletActionRequest,
					PrincipalException.class.getName()));

			_assertStatus(mbMessage, WorkflowConstants.STATUS_DENIED);
			_assertStatus(otherMBMessage, WorkflowConstants.STATUS_DENIED);
		}
	}

	@FeatureFlags(featureFlags = @FeatureFlag("LPD-40706"))
	@Test
	public void testRender() throws Exception {
		try (ConfigurationTemporarySwapper configurationTemporarySwapper =
				new ConfigurationTemporarySwapper(
					"com.liferay.akismet.internal.configuration." +
						"AkismetServiceConfiguration",
					HashMapDictionaryBuilder.<String, Object>put(
						"akismetApiKey", RandomTestUtil.randomString()
					).put(
						"messageBoardsEnabled", false
					).build())) {

			Group group = GroupTestUtil.addGroup();

			User user = UserTestUtil.addGroupUser(
				group, RoleConstants.SITE_ADMINISTRATOR);

			MBMessage mbMessage = _addDeniedMessage(group);

			Portlet portlet = _getPortlet();

			MockLiferayPortletRenderRequest mockLiferayPortletRenderRequest =
				_render(
					group, mbMessage.getMessageId(), "/view_thread_message.jsp",
					portlet, user);

			Assert.assertTrue(
				SessionErrors.isEmpty(mockLiferayPortletRenderRequest));
			Assert.assertEquals(
				mbMessage,
				mockLiferayPortletRenderRequest.getAttribute(
					WebKeys.MESSAGE_BOARDS_MESSAGE));

			mockLiferayPortletRenderRequest = _render(
				group, 0, "/view.jsp", portlet, user);

			Assert.assertTrue(
				SessionErrors.isEmpty(mockLiferayPortletRenderRequest));

			Group otherGroup = GroupTestUtil.addGroup();

			_userLocalService.addGroupUser(
				otherGroup.getGroupId(), user.getUserId());

			UserTestUtil.addUserGroupRole(
				user.getUserId(), otherGroup.getGroupId(),
				RoleConstants.SITE_ADMINISTRATOR);

			MBMessage otherMBMessage = _addDeniedMessage(otherGroup);

			_testRender(
				PrincipalException.class, group, otherMBMessage.getMessageId(),
				"/META-INF/resources/view_thread_message.jsp", portlet, user);
			_testRender(
				PrincipalException.class, group, otherMBMessage.getMessageId(),
				"/view_thread_message.jsp", portlet, user);

			_testRender(
				NoSuchMessageException.class, group,
				RandomTestUtil.randomLong(), "/view_thread_message.jsp",
				portlet, user);

			_company = CompanyTestUtil.addCompany();

			User adminUser = UserTestUtil.getAdminUser(_company.getCompanyId());

			Group companyGroup = GroupTestUtil.addGroup(
				_company.getCompanyId(), adminUser.getUserId(), 0);

			MBMessage companyMBMessage = null;

			try (SafeCloseable safeCloseable =
					CompanyThreadLocal.setCompanyIdWithSafeCloseable(
						_company.getCompanyId())) {

				companyMBMessage = _addDeniedMessage(companyGroup);
			}

			_testRender(
				PrincipalException.MustHavePermission.class, group,
				companyMBMessage.getMessageId(), "/view_thread_message.jsp",
				portlet, user);
		}
	}

	private MBMessage _addDeniedMessage(Group group) throws Exception {
		MBMessage mbMessage = _mbMessageLocalService.addMessage(
			group.getCreatorUserId(), RandomTestUtil.randomString(),
			group.getGroupId(), MBCategoryConstants.DEFAULT_PARENT_CATEGORY_ID,
			RandomTestUtil.randomString(), RandomTestUtil.randomString(),
			"html", Collections.emptyList(), false, 0, false,
			ServiceContextTestUtil.getServiceContext(
				group.getGroupId(), group.getCreatorUserId()));

		_mbMessageLocalService.updateStatus(
			group.getCreatorUserId(), mbMessage.getMessageId(),
			WorkflowConstants.STATUS_DENIED,
			ServiceContextTestUtil.getServiceContext(
				group.getGroupId(), group.getCreatorUserId()),
			new HashMap<>());

		return mbMessage;
	}

	private void _assertStatus(MBMessage mbMessage, int status)
		throws Exception {

		mbMessage = _mbMessageLocalService.getMessage(mbMessage.getMessageId());

		Assert.assertEquals(status, mbMessage.getStatus());
	}

	private Portlet _getPortlet() throws Exception {
		Bundle bundle = FrameworkUtil.getBundle(ModerationPortletTest.class);

		ServiceTracker<Portlet, Portlet> serviceTracker =
			ServiceTrackerFactory.open(
				bundle.getBundleContext(),
				StringBundler.concat(
					"(&(jakarta.portlet.name=", _PORTLET_NAME, ")(objectClass=",
					Portlet.class.getName(), "))"),
				null);

		try {
			return serviceTracker.waitForService(10_000);
		}
		finally {
			serviceTracker.close();
		}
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

	private MockLiferayPortletActionRequest _processAction(
			Group group, Portlet portlet, User user, MBMessage... mbMessages)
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

		long[] messageIds = new long[mbMessages.length];

		for (int i = 0; i < mbMessages.length; i++) {
			messageIds[i] = mbMessages[i].getMessageId();
		}

		mockLiferayPortletActionRequest.setParameter(
			"notSpamMBMessageIds", StringUtil.merge(messageIds));
		mockLiferayPortletActionRequest.setPortletSession(
			new MockPortletSession());

		portlet.processAction(
			mockLiferayPortletActionRequest,
			new MockLiferayPortletActionResponse());

		return mockLiferayPortletActionRequest;
	}

	private MockLiferayPortletRenderRequest _render(
			Group group, long messageId, String mvcPath, Portlet portlet,
			User user)
		throws Exception {

		UserTestUtil.setUser(user);

		MockLiferayPortletRenderRequest mockLiferayPortletRenderRequest =
			new MockLiferayPortletRenderRequest();

		mockLiferayPortletRenderRequest.setAttribute(
			JavaConstants.JAKARTA_PORTLET_CONFIG,
			PortletConfigFactoryUtil.create(
				_portletLocalService.getPortletById(_PORTLET_NAME), null));
		mockLiferayPortletRenderRequest.setAttribute(
			MVCRenderConstants.
				PORTLET_CONTEXT_OVERRIDE_REQUEST_ATTIBUTE_NAME_PREFIX +
					"/view.jsp",
			new MockLiferayPortletContext("/view.jsp"));
		mockLiferayPortletRenderRequest.setAttribute(
			MVCRenderConstants.
				PORTLET_CONTEXT_OVERRIDE_REQUEST_ATTIBUTE_NAME_PREFIX + mvcPath,
			new MockLiferayPortletContext(mvcPath));
		mockLiferayPortletRenderRequest.setAttribute(
			WebKeys.PORTLET_ID, _PORTLET_NAME);
		mockLiferayPortletRenderRequest.setAttribute(
			WebKeys.THEME_DISPLAY,
			_getThemeDisplay(
				group,
				LayoutTestUtil.addTypePortletLayout(
					TestPropsValues.getGroupId()),
				user));
		mockLiferayPortletRenderRequest.setParameter(
			"messageId", String.valueOf(messageId));
		mockLiferayPortletRenderRequest.setParameter("mvcPath", mvcPath);
		mockLiferayPortletRenderRequest.setPortletSession(
			new MockPortletSession());

		portlet.render(
			mockLiferayPortletRenderRequest,
			new MockLiferayPortletRenderResponse());

		return mockLiferayPortletRenderRequest;
	}

	private void _testRender(
			Class<?> exceptionClass, Group group, long messageId,
			String mvcPath, Portlet portlet, User user)
		throws Exception {

		MockLiferayPortletRenderRequest mockLiferayPortletRenderRequest =
			_render(group, messageId, mvcPath, portlet, user);

		Assert.assertTrue(
			SessionErrors.contains(
				mockLiferayPortletRenderRequest, exceptionClass));
		Assert.assertNull(
			mockLiferayPortletRenderRequest.getAttribute(
				WebKeys.MESSAGE_BOARDS_MESSAGE));
	}

	private static final String _PORTLET_NAME =
		"com_liferay_akismet_web_portlet_ModerationPortlet";

	@DeleteAfterTestRun
	private Company _company;

	@Inject
	private CompanyLocalService _companyLocalService;

	@Inject
	private MBMessageLocalService _mbMessageLocalService;

	@Inject
	private PortletLocalService _portletLocalService;

	@Inject
	private UserLocalService _userLocalService;

}