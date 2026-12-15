/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.webdav.methods.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.document.library.kernel.model.DLFileEntry;
import com.liferay.document.library.kernel.model.DLFolderConstants;
import com.liferay.document.library.kernel.service.DLAppLocalService;
import com.liferay.document.library.kernel.store.DLStoreUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.ResourceConstants;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.role.RoleConstants;
import com.liferay.portal.kernel.repository.model.FileEntry;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.servlet.HttpHeaders;
import com.liferay.portal.kernel.servlet.ProtectedServletRequest;
import com.liferay.portal.kernel.test.TestInfo;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.RoleTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.util.ContentTypes;
import com.liferay.portal.kernel.webdav.methods.Method;
import com.liferay.portal.test.log.LogCapture;
import com.liferay.portal.test.log.LogEntry;
import com.liferay.portal.test.log.LoggerTestUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.webdav.WebDAVServlet;
import com.liferay.portal.webdav.methods.GetMethodImpl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.List;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * @author Jorge Avalos
 */
@RunWith(Arquillian.class)
public class GetMethodImplTest {

	@ClassRule
	@Rule
	public static final LiferayIntegrationTestRule liferayIntegrationTestRule =
		new LiferayIntegrationTestRule();

	@Test
	@TestInfo("LPD-121686")
	public void testProcess() throws Exception {
		Group group = GroupTestUtil.addGroup();

		byte[] bytes = RandomTestUtil.randomBytes();
		String title = RandomTestUtil.randomString();

		FileEntry fileEntry = _dlAppLocalService.addFileEntry(
			null, TestPropsValues.getUserId(), group.getGroupId(),
			DLFolderConstants.DEFAULT_PARENT_FOLDER_ID, title,
			ContentTypes.TEXT_PLAIN, title, null, null, null, bytes, null, null,
			null, ServiceContextTestUtil.getServiceContext(group.getGroupId()));

		User user = UserTestUtil.addGroupUser(group, RoleConstants.SITE_MEMBER);

		MockHttpServletResponse mockHttpServletResponse = _get(
			fileEntry, group, user.getUserId());

		Assert.assertArrayEquals(
			bytes, mockHttpServletResponse.getContentAsByteArray());

		DLFileEntry dlFileEntry = (DLFileEntry)fileEntry.getModel();

		DLStoreUtil.deleteFile(
			dlFileEntry.getCompanyId(), dlFileEntry.getDataRepositoryId(),
			dlFileEntry.getName());

		try (LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				GetMethodImpl.class.getName(), LoggerTestUtil.ERROR)) {

			mockHttpServletResponse = _get(fileEntry, group, user.getUserId());

			Assert.assertEquals(
				HttpServletResponse.SC_NOT_FOUND,
				mockHttpServletResponse.getStatus());

			List<LogEntry> logEntries = logCapture.getLogEntries();

			Assert.assertEquals(logEntries.toString(), 1, logEntries.size());
		}

		RoleTestUtil.removeResourcePermission(
			RoleConstants.GUEST, DLFileEntry.class.getName(),
			ResourceConstants.SCOPE_INDIVIDUAL,
			String.valueOf(fileEntry.getFileEntryId()), ActionKeys.DOWNLOAD);
		RoleTestUtil.removeResourcePermission(
			RoleConstants.SITE_MEMBER, DLFileEntry.class.getName(),
			ResourceConstants.SCOPE_INDIVIDUAL,
			String.valueOf(fileEntry.getFileEntryId()), ActionKeys.DOWNLOAD);

		mockHttpServletResponse = _get(fileEntry, group, user.getUserId());

		Assert.assertEquals(
			HttpServletResponse.SC_FORBIDDEN,
			mockHttpServletResponse.getStatus());

		GroupTestUtil.deleteGroup(group);

		_userLocalService.deleteUser(user);
	}

	private MockHttpServletResponse _get(
			FileEntry fileEntry, Group group, long userId)
		throws Exception {

		MockHttpServletRequest mockHttpServletRequest =
			new MockHttpServletRequest();

		mockHttpServletRequest.addHeader(HttpHeaders.USER_AGENT, "litmus");
		mockHttpServletRequest.setContextPath("/webdav");
		mockHttpServletRequest.setMethod(Method.GET);
		mockHttpServletRequest.setPathInfo(
			StringBundler.concat(
				group.getFriendlyURL(), "/document_library/",
				fileEntry.getTitle()));

		MockHttpServletResponse mockHttpServletResponse =
			new MockHttpServletResponse();

		_webDAVServlet.service(
			new ProtectedServletRequest(
				mockHttpServletRequest, String.valueOf(userId),
				HttpServletRequest.DIGEST_AUTH),
			mockHttpServletResponse);

		return mockHttpServletResponse;
	}

	@Inject
	private DLAppLocalService _dlAppLocalService;

	@Inject
	private UserLocalService _userLocalService;

	private final WebDAVServlet _webDAVServlet = new WebDAVServlet();

}