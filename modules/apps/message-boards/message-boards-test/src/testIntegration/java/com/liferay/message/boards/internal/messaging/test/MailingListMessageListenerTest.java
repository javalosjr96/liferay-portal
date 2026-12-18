/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.message.boards.internal.messaging.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.mail.kernel.service.MailService;
import com.liferay.message.boards.model.MBCategory;
import com.liferay.message.boards.model.MBMessage;
import com.liferay.message.boards.service.MBCategoryLocalService;
import com.liferay.message.boards.service.MBMessageLocalService;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.dao.orm.QueryUtil;
import com.liferay.portal.kernel.messaging.DestinationNames;
import com.liferay.portal.kernel.messaging.MessageListener;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.security.auth.PrincipalThreadLocal;
import com.liferay.portal.kernel.security.permission.PermissionCheckerFactoryUtil;
import com.liferay.portal.kernel.security.permission.PermissionThreadLocal;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DataGuard;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import jakarta.mail.Message;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

import java.lang.reflect.Constructor;

import java.util.List;

import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author Jorge Avalos
 */
@DataGuard(scope = DataGuard.Scope.METHOD)
@RunWith(Arquillian.class)
public class MailingListMessageListenerTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Before
	public void setUp() throws Exception {
		_group = GroupTestUtil.addGroup();

		_mbCategory = _mbCategoryLocalService.addCategory(
			null, TestPropsValues.getUserId(), 0, RandomTestUtil.randomString(),
			RandomTestUtil.randomString(),
			ServiceContextTestUtil.getServiceContext(
				_group.getGroupId(), TestPropsValues.getUserId()));

		_user = UserTestUtil.addUser(_group.getGroupId());
	}

	@Test
	public void testProcessMessages() throws Exception {
		_processMessages(true, null);

		List<MBMessage> mbMessages = _mbMessageLocalService.getCategoryMessages(
			_group.getGroupId(), _mbCategory.getCategoryId(),
			WorkflowConstants.STATUS_ANY, QueryUtil.ALL_POS, QueryUtil.ALL_POS);

		MBMessage mbMessage = mbMessages.get(0);

		Assert.assertEquals(TestPropsValues.getUserId(), mbMessage.getUserId());
		Assert.assertTrue(mbMessage.isAnonymous());

		_processMessages(
			true,
			StringBundler.concat(
				"<mb_message.", _mbCategory.getCategoryId(), ".",
				mbMessage.getMessageId(), "@", RandomTestUtil.randomString(),
				">"));

		List<MBMessage> childMBMessages =
			_mbMessageLocalService.getChildMessages(
				mbMessage.getMessageId(), WorkflowConstants.STATUS_ANY);

		MBMessage childMBMessage = childMBMessages.get(0);

		Assert.assertEquals(
			TestPropsValues.getUserId(), childMBMessage.getUserId());
		Assert.assertTrue(childMBMessage.isAnonymous());

		Assert.assertEquals(
			childMBMessages.toString(), 1, childMBMessages.size());
		Assert.assertEquals(mbMessages.toString(), 1, mbMessages.size());
	}

	@Test
	public void testProcessMessagesWithAnonymousEmailsNotAllowed()
		throws Exception {

		_processMessages(false, null);

		Assert.assertEquals(
			0,
			_mbMessageLocalService.getCategoryMessagesCount(
				_group.getGroupId(), _mbCategory.getCategoryId(),
				WorkflowConstants.STATUS_ANY));
	}

	private void _processMessages(boolean allowAnonymous, String inReplyTo)
		throws Exception {

		Class<?> messageListenerClass = _messageListener.getClass();

		ClassLoader classLoader = messageListenerClass.getClassLoader();

		Class<?> mailingListRequestClass = classLoader.loadClass(
			"com.liferay.message.boards.internal.messaging.MailingListRequest");

		Constructor<?> constructor = mailingListRequestClass.getConstructor();

		Object mailingListRequest = constructor.newInstance();

		ReflectionTestUtil.invoke(
			mailingListRequest, "setAllowAnonymous",
			new Class<?>[] {boolean.class}, allowAnonymous);
		ReflectionTestUtil.invoke(
			mailingListRequest, "setCategoryId", new Class<?>[] {long.class},
			_mbCategory.getCategoryId());
		ReflectionTestUtil.invoke(
			mailingListRequest, "setCompanyId", new Class<?>[] {long.class},
			_group.getCompanyId());
		ReflectionTestUtil.invoke(
			mailingListRequest, "setGroupId", new Class<?>[] {long.class},
			_group.getGroupId());
		ReflectionTestUtil.invoke(
			mailingListRequest, "setUserId", new Class<?>[] {long.class},
			TestPropsValues.getUserId());

		MimeMessage mimeMessage = new MimeMessage(_mailService.getSession());

		mimeMessage.setFrom(new InternetAddress(_user.getEmailAddress()));

		if (inReplyTo != null) {
			mimeMessage.setHeader("In-Reply-To", inReplyTo);
		}

		mimeMessage.setSubject(RandomTestUtil.randomString());
		mimeMessage.setText(RandomTestUtil.randomString());

		try {
			ReflectionTestUtil.invoke(
				_messageListener, "_processMessages",
				new Class<?>[] {mailingListRequestClass, Message[].class},
				mailingListRequest, new Message[] {mimeMessage});
		}
		finally {
			PermissionThreadLocal.setPermissionChecker(
				PermissionCheckerFactoryUtil.create(TestPropsValues.getUser()));
			PrincipalThreadLocal.setName(TestPropsValues.getUserId());

			ReflectionTestUtil.invoke(
				classLoader.loadClass(
					"com.liferay.message.boards.internal.util." +
						"MailingListThreadLocal"),
				"setSourceMailingList", new Class<?>[] {boolean.class}, false);
		}
	}

	@DeleteAfterTestRun
	private Group _group;

	@Inject
	private MailService _mailService;

	private MBCategory _mbCategory;

	@Inject
	private MBCategoryLocalService _mbCategoryLocalService;

	@Inject
	private MBMessageLocalService _mbMessageLocalService;

	@Inject(
		filter = "destination.name=" + DestinationNames.MESSAGE_BOARDS_MAILING_LIST
	)
	private MessageListener _messageListener;

	@DeleteAfterTestRun
	private User _user;

}