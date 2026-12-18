/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.message.boards.service.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.message.boards.constants.MBCategoryConstants;
import com.liferay.message.boards.constants.MBMessageConstants;
import com.liferay.message.boards.constants.MBThreadConstants;
import com.liferay.message.boards.model.MBCategory;
import com.liferay.message.boards.model.MBMessage;
import com.liferay.message.boards.model.MBThread;
import com.liferay.message.boards.service.MBCategoryLocalServiceUtil;
import com.liferay.message.boards.service.MBMessageLocalServiceUtil;
import com.liferay.message.boards.service.MBThreadLocalServiceUtil;
import com.liferay.message.boards.service.MBThreadServiceUtil;
import com.liferay.message.boards.test.util.MBTestUtil;
import com.liferay.petra.function.UnsafeRunnable;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.dao.orm.QueryDefinition;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.role.RoleConstants;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.portal.kernel.security.permission.PermissionCheckerFactoryUtil;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.test.context.ContextUserReplace;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.util.Constants;
import com.liferay.portal.kernel.util.ObjectValuePair;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import java.io.InputStream;

import java.util.Collections;
import java.util.List;

import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author Sergio González
 */
@RunWith(Arquillian.class)
public class MBThreadServiceTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Before
	public void setUp() throws Exception {
		_group = GroupTestUtil.addGroup();

		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(
				_group.getGroupId(), TestPropsValues.getUserId());

		MBTestUtil.populateNotificationsServiceContext(
			serviceContext, Constants.ADD);

		_category = MBCategoryLocalServiceUtil.addCategory(
			null, TestPropsValues.getUserId(),
			MBCategoryConstants.DEFAULT_PARENT_CATEGORY_ID,
			RandomTestUtil.randomString(), StringPool.BLANK, serviceContext);
	}

	@Test
	public void testGetThreadsCountWithAnyStatus() throws Exception {
		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(
				_group.getGroupId(), TestPropsValues.getUserId());

		MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), false,
			serviceContext);

		MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), true,
			serviceContext);

		QueryDefinition<MBThread> queryDefinition = new QueryDefinition<>(
			WorkflowConstants.STATUS_ANY);

		Assert.assertEquals(
			2,
			MBThreadServiceUtil.getThreadsCount(
				_group.getGroupId(), _category.getCategoryId(),
				queryDefinition));
	}

	@Test
	public void testGetThreadsCountWithApprovedStatus() throws Exception {
		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(
				_group.getGroupId(), TestPropsValues.getUserId());

		MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), false,
			serviceContext);

		MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), true,
			serviceContext);

		QueryDefinition<MBThread> queryDefinition = new QueryDefinition<>(
			WorkflowConstants.STATUS_APPROVED);

		Assert.assertEquals(
			1,
			MBThreadServiceUtil.getThreadsCount(
				_group.getGroupId(), _category.getCategoryId(),
				queryDefinition));
	}

	@Test
	public void testGetThreadsCountWithApprovedStatusAndOwnerReturnsDraft()
		throws Exception {

		User user = UserTestUtil.addGroupUser(_group, RoleConstants.POWER_USER);

		MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), false,
			ServiceContextTestUtil.getServiceContext(
				_group.getGroupId(), user.getUserId()));

		PermissionChecker permissionChecker =
			PermissionCheckerFactoryUtil.create(user);

		try (ContextUserReplace contextUserReplace = new ContextUserReplace(
				user, permissionChecker)) {

			QueryDefinition<MBThread> queryDefinition = new QueryDefinition<>(
				WorkflowConstants.STATUS_APPROVED, user.getUserId(), true);

			Assert.assertEquals(
				1,
				MBThreadServiceUtil.getThreadsCount(
					_group.getGroupId(), _category.getCategoryId(),
					queryDefinition));
		}
	}

	@Test
	public void testGetThreadsCountWithApprovedStatusAndWithoutOwnerDoesNotReturnDraft()
		throws Exception {

		User user = UserTestUtil.addGroupUser(_group, RoleConstants.POWER_USER);

		MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), false,
			ServiceContextTestUtil.getServiceContext(
				_group.getGroupId(), user.getUserId()));

		PermissionChecker permissionChecker =
			PermissionCheckerFactoryUtil.create(user);

		try (ContextUserReplace contextUserReplace = new ContextUserReplace(
				user, permissionChecker)) {

			QueryDefinition<MBThread> queryDefinition = new QueryDefinition<>(
				WorkflowConstants.STATUS_APPROVED, user.getUserId(), false);

			Assert.assertEquals(
				0,
				MBThreadServiceUtil.getThreadsCount(
					_group.getGroupId(), _category.getCategoryId(),
					queryDefinition));
		}
	}

	@Test
	public void testGetThreadsCountWithDraftStatus() throws Exception {
		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(
				_group.getGroupId(), TestPropsValues.getUserId());

		MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), false,
			serviceContext);

		MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), true,
			serviceContext);

		QueryDefinition<MBThread> queryDefinition = new QueryDefinition<>(
			WorkflowConstants.STATUS_DRAFT);

		Assert.assertEquals(
			1,
			MBThreadServiceUtil.getThreadsCount(
				_group.getGroupId(), _category.getCategoryId(),
				queryDefinition));
	}

	@Test
	public void testGetThreadsCountWithoutPermissions() throws Exception {
		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(
				_group.getGroupId(), TestPropsValues.getUserId());

		serviceContext.setAddGroupPermissions(false);
		serviceContext.setAddGuestPermissions(false);

		MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), true,
			serviceContext);

		User user = UserTestUtil.addGroupUser(_group, RoleConstants.POWER_USER);

		PermissionChecker permissionChecker =
			PermissionCheckerFactoryUtil.create(user);

		try (ContextUserReplace contextUserReplace = new ContextUserReplace(
				user, permissionChecker)) {

			QueryDefinition<MBThread> queryDefinition = new QueryDefinition<>(
				WorkflowConstants.STATUS_ANY);

			Assert.assertEquals(
				0,
				MBThreadServiceUtil.getThreadsCount(
					_group.getGroupId(), _category.getCategoryId(),
					queryDefinition));
		}
	}

	@Test
	public void testGetThreadsWithAnyStatus() throws Exception {
		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(
				_group.getGroupId(), TestPropsValues.getUserId());

		MBMessage draftMessage = MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), false,
			serviceContext);

		MBMessage approvedMessage = MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), true,
			serviceContext);

		QueryDefinition<MBThread> queryDefinition = new QueryDefinition<>(
			WorkflowConstants.STATUS_ANY);

		List<MBThread> threads = MBThreadServiceUtil.getThreads(
			_group.getGroupId(), _category.getCategoryId(), queryDefinition);

		Assert.assertTrue(threads.contains(draftMessage.getThread()));
		Assert.assertTrue(threads.contains(approvedMessage.getThread()));
		Assert.assertEquals(threads.toString(), 2, threads.size());
	}

	@Test
	public void testGetThreadsWithApprovedStatus() throws Exception {
		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(
				_group.getGroupId(), TestPropsValues.getUserId());

		MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), false,
			serviceContext);

		MBMessage approvedMessage = MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), true,
			serviceContext);

		QueryDefinition<MBThread> queryDefinition = new QueryDefinition<>(
			WorkflowConstants.STATUS_APPROVED);

		List<MBThread> threads = MBThreadServiceUtil.getThreads(
			_group.getGroupId(), _category.getCategoryId(), queryDefinition);

		Assert.assertEquals(approvedMessage.getThread(), threads.get(0));

		Assert.assertEquals(threads.toString(), 1, threads.size());
	}

	@Test
	public void testGetThreadsWithApprovedStatusAndOwnerReturnsDraft()
		throws Exception {

		User user = UserTestUtil.addGroupUser(_group, RoleConstants.POWER_USER);

		MBMessage draftMessage = MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), false,
			ServiceContextTestUtil.getServiceContext(
				_group.getGroupId(), user.getUserId()));

		PermissionChecker permissionChecker =
			PermissionCheckerFactoryUtil.create(user);

		try (ContextUserReplace contextUserReplace = new ContextUserReplace(
				user, permissionChecker)) {

			QueryDefinition<MBThread> queryDefinition = new QueryDefinition<>(
				WorkflowConstants.STATUS_APPROVED, user.getUserId(), true);

			List<MBThread> threads = MBThreadServiceUtil.getThreads(
				_group.getGroupId(), _category.getCategoryId(),
				queryDefinition);

			Assert.assertEquals(draftMessage.getThread(), threads.get(0));

			Assert.assertEquals(threads.toString(), 1, threads.size());
		}
	}

	@Test
	public void testGetThreadsWithApprovedStatusAndWithoutOwnerDoesNotReturnDraft()
		throws Exception {

		User user = UserTestUtil.addGroupUser(_group, RoleConstants.POWER_USER);

		MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), false,
			ServiceContextTestUtil.getServiceContext(
				_group.getGroupId(), user.getUserId()));

		PermissionChecker permissionChecker =
			PermissionCheckerFactoryUtil.create(user);

		try (ContextUserReplace contextUserReplace = new ContextUserReplace(
				user, permissionChecker)) {

			QueryDefinition<MBThread> queryDefinition = new QueryDefinition<>(
				WorkflowConstants.STATUS_APPROVED, user.getUserId(), false);

			List<MBThread> threads = MBThreadServiceUtil.getThreads(
				_group.getGroupId(), _category.getCategoryId(),
				queryDefinition);

			Assert.assertEquals(threads.toString(), 0, threads.size());
		}
	}

	@Test
	public void testGetThreadsWithDraftStatus() throws Exception {
		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(
				_group.getGroupId(), TestPropsValues.getUserId());

		MBMessage draftMessage = MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), false,
			serviceContext);

		MBTestUtil.addMessageWithWorkflow(
			_group.getGroupId(), _category.getCategoryId(),
			StringUtil.randomString(), StringUtil.randomString(), true,
			serviceContext);

		QueryDefinition<MBThread> queryDefinition = new QueryDefinition<>(
			WorkflowConstants.STATUS_DRAFT);

		List<MBThread> threads = MBThreadServiceUtil.getThreads(
			_group.getGroupId(), _category.getCategoryId(), queryDefinition);

		Assert.assertEquals(draftMessage.getThread(), threads.get(0));

		Assert.assertEquals(threads.toString(), 1, threads.size());
	}

	@Test
	public void testMoveThreadFromTrashWithoutMoveThreadPermission()
		throws Exception {

		User user = UserTestUtil.addUser();

		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(
				_group.getGroupId(), user.getUserId());

		MBCategory category = MBCategoryLocalServiceUtil.addCategory(
			null, user.getUserId(),
			MBCategoryConstants.DEFAULT_PARENT_CATEGORY_ID,
			RandomTestUtil.randomString(), StringPool.BLANK, serviceContext);

		List<ObjectValuePair<String, InputStream>> inputStreamOVPs =
			Collections.emptyList();

		MBMessage message = MBMessageLocalServiceUtil.addMessage(
			user.getUserId(), RandomTestUtil.randomString(),
			_group.getGroupId(), category.getCategoryId(),
			RandomTestUtil.randomString(), RandomTestUtil.randomString(),
			MBMessageConstants.DEFAULT_FORMAT, inputStreamOVPs, false,
			MBThreadConstants.PRIORITY_NOT_GIVEN, false, serviceContext);

		MBThreadLocalServiceUtil.moveThreadToTrash(
			user.getUserId(), message.getThreadId());

		MBCategory userCategory = MBCategoryLocalServiceUtil.addCategory(
			null, user.getUserId(),
			MBCategoryConstants.DEFAULT_PARENT_CATEGORY_ID,
			RandomTestUtil.randomString(), StringPool.BLANK, serviceContext);

		try (ContextUserReplace contextUserReplace = new ContextUserReplace(
				user, PermissionCheckerFactoryUtil.create(user))) {

			_assertMustHavePermission(
				ActionKeys.MOVE_THREAD,
				() -> MBThreadServiceUtil.moveThreadFromTrash(
					_category.getCategoryId(), message.getThreadId()));

			_assertCategoryId(message.getThreadId(), category.getCategoryId());

			MBThreadServiceUtil.moveThreadFromTrash(
				userCategory.getCategoryId(), message.getThreadId());

			_assertCategoryId(
				message.getThreadId(), userCategory.getCategoryId());
		}
	}

	private void _assertCategoryId(long threadId, long expectedCategoryId)
		throws Exception {

		MBThread thread = MBThreadLocalServiceUtil.getThread(threadId);

		Assert.assertEquals(expectedCategoryId, thread.getCategoryId());
	}

	private void _assertMustHavePermission(
			String actionId, UnsafeRunnable<Exception> unsafeRunnable)
		throws Exception {

		try {
			unsafeRunnable.run();

			Assert.fail();
		}
		catch (PrincipalException.MustHavePermission principalException) {
			String message = principalException.getMessage();

			Assert.assertTrue(message, message.contains(actionId));
		}
	}

	private MBCategory _category;

	@DeleteAfterTestRun
	private Group _group;

}