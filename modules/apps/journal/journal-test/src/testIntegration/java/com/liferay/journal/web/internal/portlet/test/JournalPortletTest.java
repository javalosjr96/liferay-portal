/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.journal.web.internal.portlet.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.journal.constants.JournalFolderConstants;
import com.liferay.journal.constants.JournalPortletKeys;
import com.liferay.journal.model.JournalArticle;
import com.liferay.journal.model.JournalFolder;
import com.liferay.journal.test.util.JournalTestUtil;
import com.liferay.layout.test.util.ContentLayoutTestUtil;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Layout;
import com.liferay.portal.kernel.model.ResourceConstants;
import com.liferay.portal.kernel.model.Role;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.role.RoleConstants;
import com.liferay.portal.kernel.portlet.PortletContainerUtil;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCPortlet;
import com.liferay.portal.kernel.portlet.bridges.mvc.constants.MVCRenderConstants;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.portal.kernel.security.permission.PermissionCheckerFactoryUtil;
import com.liferay.portal.kernel.security.permission.PermissionThreadLocal;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.LayoutLocalService;
import com.liferay.portal.kernel.service.PortletLocalService;
import com.liferay.portal.kernel.service.ResourcePermissionLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.servlet.HttpMethods;
import com.liferay.portal.kernel.servlet.ServletContextPool;
import com.liferay.portal.kernel.servlet.SessionErrors;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletRenderRequest;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletRenderResponse;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.RoleTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.test.log.LogCapture;
import com.liferay.portal.test.log.LogEntry;
import com.liferay.portal.test.log.LoggerTestUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;
import com.liferay.portlet.test.MockLiferayPortletContext;

import jakarta.portlet.Portlet;
import jakarta.portlet.RenderRequest;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletContext;

import java.util.List;

import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * @author Javier Moral
 */
@RunWith(Arquillian.class)
public class JournalPortletTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Before
	public void setUp() throws Exception {
		_group = GroupTestUtil.addGroup();
	}

	@Test
	public void testDoDispatch() throws Exception {
		JournalArticle journalArticle = JournalTestUtil.addArticle(
			_group.getGroupId(),
			JournalFolderConstants.DEFAULT_PARENT_FOLDER_ID);

		journalArticle = JournalTestUtil.updateArticle(
			journalArticle, RandomTestUtil.randomString(),
			journalArticle.getContent(), true, false,
			ServiceContextTestUtil.getServiceContext(_group.getGroupId()));

		RenderRequest renderRequest = _render(journalArticle);

		Assert.assertFalse(
			SessionErrors.contains(
				renderRequest, PrincipalException.getNestedClasses()));

		PermissionChecker permissionChecker =
			PermissionThreadLocal.getPermissionChecker();

		_user = UserTestUtil.addUser();

		PermissionThreadLocal.setPermissionChecker(
			PermissionCheckerFactoryUtil.create(_user));

		renderRequest = _render(journalArticle);

		Assert.assertFalse(
			SessionErrors.contains(
				renderRequest, PrincipalException.getNestedClasses()));

		RoleTestUtil.removeResourcePermission(
			RoleConstants.GUEST, JournalArticle.class.getName(),
			ResourceConstants.SCOPE_INDIVIDUAL,
			String.valueOf(journalArticle.getResourcePrimKey()),
			ActionKeys.VIEW);

		PermissionThreadLocal.setPermissionChecker(
			PermissionCheckerFactoryUtil.create(_user));

		try (LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				"com.liferay.journal.web.internal.portlet.JournalPortlet",
				LoggerTestUtil.ERROR)) {

			renderRequest = _render(journalArticle);

			List<LogEntry> logEntries = logCapture.getLogEntries();

			LogEntry logEntry = logEntries.get(0);

			PrincipalException.MustHavePermission mustHavePermission =
				(PrincipalException.MustHavePermission)logEntry.getThrowable();

			Assert.assertArrayEquals(
				new String[] {ActionKeys.VIEW}, mustHavePermission.actionId);
			Assert.assertEquals(
				journalArticle.getResourcePrimKey(),
				mustHavePermission.resourceId);
			Assert.assertEquals(
				JournalArticle.class.getName(),
				mustHavePermission.resourceName);

			Assert.assertEquals(logEntries.toString(), 1, logEntries.size());
		}

		Assert.assertTrue(
			SessionErrors.contains(
				renderRequest, PrincipalException.getNestedClasses()));

		_testDoDispatchDefaultView();

		PermissionThreadLocal.setPermissionChecker(permissionChecker);
	}

	private RenderRequest _render(JournalArticle journalArticle)
		throws Exception {

		MockLiferayPortletRenderRequest mockLiferayPortletRenderRequest =
			new MockLiferayPortletRenderRequest();

		mockLiferayPortletRenderRequest.addParameter(
			"articleId", journalArticle.getArticleId());
		mockLiferayPortletRenderRequest.addParameter(
			"groupId", String.valueOf(journalArticle.getGroupId()));

		String path = "/view_asset_entry_usages.jsp";

		mockLiferayPortletRenderRequest.setAttribute(
			MVCRenderConstants.
				PORTLET_CONTEXT_OVERRIDE_REQUEST_ATTIBUTE_NAME_PREFIX + path,
			new MockLiferayPortletContext(path));

		String errorPath = "/error.jsp";

		mockLiferayPortletRenderRequest.setAttribute(
			MVCRenderConstants.
				PORTLET_CONTEXT_OVERRIDE_REQUEST_ATTIBUTE_NAME_PREFIX +
					errorPath,
			new MockLiferayPortletContext(errorPath));

		ThemeDisplay themeDisplay = new ThemeDisplay();

		themeDisplay.setCompany(
			_companyLocalService.getCompany(_group.getCompanyId()));
		themeDisplay.setLocale(LocaleUtil.getDefault());
		themeDisplay.setPermissionChecker(
			PermissionThreadLocal.getPermissionChecker());
		themeDisplay.setScopeGroupId(_group.getGroupId());
		themeDisplay.setUser(TestPropsValues.getUser());

		mockLiferayPortletRenderRequest.setAttribute(
			WebKeys.THEME_DISPLAY, themeDisplay);

		mockLiferayPortletRenderRequest.setParameter("mvcPath", path);

		MVCPortlet mvcPortlet = (MVCPortlet)_portlet;

		mvcPortlet.render(
			mockLiferayPortletRenderRequest,
			new MockLiferayPortletRenderResponse());

		return mockLiferayPortletRenderRequest;
	}

	private String _renderDefaultView(long folderId, String keywords)
		throws Exception {

		ServletContext servletContext = ServletContextPool.get(
			StringPool.BLANK);

		MockHttpServletRequest mockHttpServletRequest =
			new MockHttpServletRequest(
				servletContext, HttpMethods.GET, StringPool.BLANK) {

				@Override
				public RequestDispatcher getRequestDispatcher(String path) {
					return servletContext.getRequestDispatcher(path);
				}

			};

		mockHttpServletRequest.setAttribute(WebKeys.CTX, servletContext);
		mockHttpServletRequest.setAttribute(
			WebKeys.CURRENT_URL, StringPool.SLASH);

		Layout layout = _layoutLocalService.getLayout(
			_portal.getControlPanelPlid(_group.getCompanyId()));

		mockHttpServletRequest.setAttribute(WebKeys.LAYOUT, layout);

		ThemeDisplay themeDisplay = ContentLayoutTestUtil.getThemeDisplay(
			_companyLocalService.getCompany(_group.getCompanyId()), _group,
			layout);

		themeDisplay.setLifecycleRender(true);
		themeDisplay.setRequest(mockHttpServletRequest);
		themeDisplay.setTimeZone(_user.getTimeZone());
		themeDisplay.setUser(_user);

		mockHttpServletRequest.setAttribute(
			WebKeys.THEME_DISPLAY, themeDisplay);

		String namespace = _portal.getPortletNamespace(
			JournalPortletKeys.JOURNAL);

		mockHttpServletRequest.setParameter(
			namespace + "folderId", String.valueOf(folderId));
		mockHttpServletRequest.setParameter(namespace + "keywords", keywords);

		mockHttpServletRequest.setParameter(
			"doAsGroupId", String.valueOf(_group.getGroupId()));
		mockHttpServletRequest.setParameter(
			"p_p_id", JournalPortletKeys.JOURNAL);

		MockHttpServletResponse mockHttpServletResponse =
			new MockHttpServletResponse();

		PortletContainerUtil.render(
			mockHttpServletRequest, mockHttpServletResponse,
			_portletLocalService.getPortletById(
				_group.getCompanyId(), JournalPortletKeys.JOURNAL));

		return mockHttpServletResponse.getContentAsString();
	}

	private void _testDoDispatchDefaultView() throws Exception {
		_role = RoleTestUtil.addRole(RoleConstants.TYPE_REGULAR);

		RoleTestUtil.addResourcePermission(
			_role, JournalPortletKeys.JOURNAL, ResourceConstants.SCOPE_COMPANY,
			String.valueOf(_role.getCompanyId()),
			ActionKeys.ACCESS_IN_CONTROL_PANEL);

		_userLocalService.addRoleUser(_role.getRoleId(), _user);

		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(_group.getGroupId());

		serviceContext.setAddGroupPermissions(false);
		serviceContext.setAddGuestPermissions(false);

		JournalFolder journalFolder = JournalTestUtil.addFolder(
			JournalFolderConstants.DEFAULT_PARENT_FOLDER_ID,
			RandomTestUtil.randomString(), serviceContext);

		_resourcePermissionLocalService.setResourcePermissions(
			_role.getCompanyId(), JournalFolder.class.getName(),
			ResourceConstants.SCOPE_INDIVIDUAL,
			String.valueOf(journalFolder.getFolderId()), _role.getRoleId(),
			new String[] {ActionKeys.VIEW});

		PermissionThreadLocal.setPermissionChecker(
			PermissionCheckerFactoryUtil.create(_user));

		String keywords = RandomTestUtil.randomString();

		String content = _renderDefaultView(
			journalFolder.getFolderId(), keywords);

		Assert.assertTrue(content.contains(journalFolder.getName()));

		RoleTestUtil.removeResourcePermission(
			_role.getName(), JournalFolder.class.getName(),
			ResourceConstants.SCOPE_INDIVIDUAL,
			String.valueOf(journalFolder.getFolderId()), ActionKeys.VIEW);

		PermissionThreadLocal.setPermissionChecker(
			PermissionCheckerFactoryUtil.create(_user));

		try (LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				"com.liferay.journal.web.internal.portlet.JournalPortlet",
				LoggerTestUtil.ERROR)) {

			content = _renderDefaultView(journalFolder.getFolderId(), keywords);

			List<LogEntry> logEntries = logCapture.getLogEntries();

			LogEntry logEntry = logEntries.get(0);

			PrincipalException.MustHavePermission mustHavePermission =
				(PrincipalException.MustHavePermission)logEntry.getThrowable();

			Assert.assertArrayEquals(
				new String[] {ActionKeys.VIEW}, mustHavePermission.actionId);
			Assert.assertEquals(
				journalFolder.getFolderId(), mustHavePermission.resourceId);
			Assert.assertEquals(
				JournalFolder.class.getName(), mustHavePermission.resourceName);

			Assert.assertEquals(logEntries.toString(), 1, logEntries.size());
		}

		Assert.assertFalse(content.contains(journalFolder.getName()));

		Assert.assertTrue(
			content.contains(
				_language.get(
					_portal.getSiteDefaultLocale(_group),
					"you-do-not-have-the-required-permissions")));

		try (LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				"com.liferay.journal.web.internal.portlet.JournalPortlet",
				LoggerTestUtil.ERROR)) {

			_renderDefaultView(RandomTestUtil.randomLong(), StringPool.BLANK);

			List<LogEntry> logEntries = logCapture.getLogEntries();

			Assert.assertTrue(logEntries.isEmpty());
		}
	}

	@Inject
	private CompanyLocalService _companyLocalService;

	@DeleteAfterTestRun
	private Group _group;

	@Inject
	private Language _language;

	@Inject
	private LayoutLocalService _layoutLocalService;

	@Inject
	private Portal _portal;

	@Inject(
		filter = "component.name=com.liferay.journal.web.internal.portlet.JournalPortlet"
	)
	private Portlet _portlet;

	@Inject
	private PortletLocalService _portletLocalService;

	@Inject
	private ResourcePermissionLocalService _resourcePermissionLocalService;

	@DeleteAfterTestRun
	private Role _role;

	@DeleteAfterTestRun
	private User _user;

	@Inject
	private UserLocalService _userLocalService;

}