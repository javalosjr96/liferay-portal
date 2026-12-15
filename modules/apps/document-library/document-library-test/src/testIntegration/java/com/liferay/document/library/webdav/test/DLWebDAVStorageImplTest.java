/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.document.library.webdav.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.document.library.kernel.model.DLFileEntry;
import com.liferay.document.library.kernel.model.DLFolderConstants;
import com.liferay.document.library.kernel.service.DLAppLocalService;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.ResourceConstants;
import com.liferay.portal.kernel.model.Role;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.role.RoleConstants;
import com.liferay.portal.kernel.repository.model.FileEntry;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.service.ResourcePermissionLocalService;
import com.liferay.portal.kernel.service.RoleLocalService;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.servlet.HttpHeaders;
import com.liferay.portal.kernel.servlet.ProtectedServletRequest;
import com.liferay.portal.kernel.test.TestInfo;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.util.ContentTypes;
import com.liferay.portal.kernel.util.FileUtil;
import com.liferay.portal.kernel.webdav.methods.Method;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.webdav.WebDAVServlet;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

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
public class DLWebDAVStorageImplTest {

	@ClassRule
	@Rule
	public static final LiferayIntegrationTestRule liferayIntegrationTestRule =
		new LiferayIntegrationTestRule();

	@Test
	@TestInfo("LPD-121686")
	public void testCopySimpleResource() throws Exception {
		Group group = GroupTestUtil.addGroup();

		byte[] bytes = RandomTestUtil.randomBytes();

		FileEntry fileEntry = _addFileEntry(
			bytes, group, RandomTestUtil.randomString());

		_setActionIds(fileEntry, ActionKeys.DOWNLOAD, ActionKeys.VIEW);

		User user = UserTestUtil.addGroupUser(group, RoleConstants.SITE_MEMBER);

		Assert.assertEquals(
			HttpServletResponse.SC_CREATED,
			_service(
				"copy1.txt", fileEntry, group, Method.COPY, "litmus",
				user.getUserId()));

		FileEntry copyFileEntry = _dlAppLocalService.fetchFileEntryByFileName(
			group.getGroupId(), DLFolderConstants.DEFAULT_PARENT_FOLDER_ID,
			"copy1.txt");

		Assert.assertArrayEquals(
			bytes, FileUtil.getBytes(copyFileEntry.getContentStream()));

		_setActionIds(fileEntry, ActionKeys.VIEW);

		Assert.assertEquals(
			HttpServletResponse.SC_FORBIDDEN,
			_service(
				"copy2.txt", fileEntry, group, Method.COPY, "litmus",
				user.getUserId()));
		Assert.assertNull(
			_dlAppLocalService.fetchFileEntryByFileName(
				group.getGroupId(), DLFolderConstants.DEFAULT_PARENT_FOLDER_ID,
				"copy2.txt"));

		GroupTestUtil.deleteGroup(group);

		_userLocalService.deleteUser(user);
	}

	@Test
	@TestInfo("LPD-121686")
	public void testMoveSimpleResource() throws Exception {
		Group group = GroupTestUtil.addGroup();

		byte[] destinationBytes = RandomTestUtil.randomBytes();

		FileEntry destinationFileEntry = _addFileEntry(
			destinationBytes, group, "destination.txt");

		byte[] bytes = RandomTestUtil.randomBytes();

		FileEntry fileEntry = _addFileEntry(
			bytes, group, RandomTestUtil.randomString());

		_setActionIds(destinationFileEntry, ActionKeys.UPDATE, ActionKeys.VIEW);
		_setActionIds(fileEntry, ActionKeys.DELETE, ActionKeys.VIEW);

		User user = UserTestUtil.addGroupUser(group, RoleConstants.SITE_MEMBER);

		Assert.assertEquals(
			HttpServletResponse.SC_FORBIDDEN,
			_service(
				"destination.txt", fileEntry, group, Method.MOVE, "WebDAVFS",
				user.getUserId()));

		destinationFileEntry = _dlAppLocalService.getFileEntry(
			destinationFileEntry.getFileEntryId());

		Assert.assertArrayEquals(
			destinationBytes,
			FileUtil.getBytes(destinationFileEntry.getContentStream()));

		_setActionIds(
			fileEntry, ActionKeys.DELETE, ActionKeys.DOWNLOAD, ActionKeys.VIEW);

		Assert.assertEquals(
			HttpServletResponse.SC_CREATED,
			_service(
				"destination.txt", fileEntry, group, Method.MOVE, "WebDAVFS",
				user.getUserId()));

		destinationFileEntry = _dlAppLocalService.getFileEntry(
			destinationFileEntry.getFileEntryId());

		Assert.assertArrayEquals(
			bytes, FileUtil.getBytes(destinationFileEntry.getContentStream()));

		GroupTestUtil.deleteGroup(group);

		_userLocalService.deleteUser(user);
	}

	private FileEntry _addFileEntry(byte[] bytes, Group group, String title)
		throws Exception {

		return _dlAppLocalService.addFileEntry(
			null, TestPropsValues.getUserId(), group.getGroupId(),
			DLFolderConstants.DEFAULT_PARENT_FOLDER_ID, title,
			ContentTypes.TEXT_PLAIN, title, null, null, null, bytes, null, null,
			null, ServiceContextTestUtil.getServiceContext(group.getGroupId()));
	}

	private int _service(
			String destinationTitle, FileEntry fileEntry, Group group,
			String method, String userAgent, long userId)
		throws Exception {

		String pathInfo = StringBundler.concat(
			group.getFriendlyURL(), "/document_library/", fileEntry.getTitle());

		MockHttpServletRequest mockHttpServletRequest =
			new MockHttpServletRequest(method, "/webdav" + pathInfo);

		mockHttpServletRequest.addHeader(
			"Destination",
			StringBundler.concat(
				group.getFriendlyURL(), "/document_library/",
				destinationTitle));
		mockHttpServletRequest.addHeader("Overwrite", "F");
		mockHttpServletRequest.addHeader(HttpHeaders.USER_AGENT, userAgent);
		mockHttpServletRequest.setContextPath("/webdav");
		mockHttpServletRequest.setPathInfo(pathInfo);

		MockHttpServletResponse mockHttpServletResponse =
			new MockHttpServletResponse();

		_webDAVServlet.service(
			new ProtectedServletRequest(
				mockHttpServletRequest, String.valueOf(userId),
				HttpServletRequest.DIGEST_AUTH),
			mockHttpServletResponse);

		return mockHttpServletResponse.getStatus();
	}

	private void _setActionIds(FileEntry fileEntry, String... actionIds)
		throws Exception {

		Role guestRole = _roleLocalService.getRole(
			fileEntry.getCompanyId(), RoleConstants.GUEST);

		_resourcePermissionLocalService.setResourcePermissions(
			fileEntry.getCompanyId(), DLFileEntry.class.getName(),
			ResourceConstants.SCOPE_INDIVIDUAL,
			String.valueOf(fileEntry.getFileEntryId()), guestRole.getRoleId(),
			new String[] {ActionKeys.VIEW});

		Role siteMemberRole = _roleLocalService.getRole(
			fileEntry.getCompanyId(), RoleConstants.SITE_MEMBER);

		_resourcePermissionLocalService.setResourcePermissions(
			fileEntry.getCompanyId(), DLFileEntry.class.getName(),
			ResourceConstants.SCOPE_INDIVIDUAL,
			String.valueOf(fileEntry.getFileEntryId()),
			siteMemberRole.getRoleId(), actionIds);
	}

	@Inject
	private DLAppLocalService _dlAppLocalService;

	@Inject
	private ResourcePermissionLocalService _resourcePermissionLocalService;

	@Inject
	private RoleLocalService _roleLocalService;

	@Inject
	private UserLocalService _userLocalService;

	private final WebDAVServlet _webDAVServlet = new WebDAVServlet();

}