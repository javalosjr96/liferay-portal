/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.knowledge.base.web.internal.social.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.knowledge.base.constants.KBCommentConstants;
import com.liferay.knowledge.base.constants.KBFolderConstants;
import com.liferay.knowledge.base.constants.KBPortletKeys;
import com.liferay.knowledge.base.model.KBArticle;
import com.liferay.knowledge.base.model.KBComment;
import com.liferay.knowledge.base.model.KBTemplate;
import com.liferay.knowledge.base.service.KBArticleLocalService;
import com.liferay.knowledge.base.service.KBCommentLocalService;
import com.liferay.knowledge.base.service.KBTemplateLocalService;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.dao.orm.QueryUtil;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.ResourceConstants;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.role.RoleConstants;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.security.permission.PermissionCheckerFactoryUtil;
import com.liferay.portal.kernel.service.ClassNameLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.RoleTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.social.kernel.model.SocialActivity;
import com.liferay.social.kernel.model.SocialActivityInterpreter;
import com.liferay.social.kernel.service.SocialActivityLocalService;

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
@RunWith(Arquillian.class)
public class KBActivityInterpreterTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Before
	public void setUp() throws Exception {
		_group = GroupTestUtil.addGroup();

		_groupUser = UserTestUtil.addGroupUser(
			_group, RoleConstants.SITE_MEMBER);

		_user = UserTestUtil.addGroupUser(_group, RoleConstants.SITE_MEMBER);

		_serviceContext = ServiceContextTestUtil.getServiceContext(
			_group.getGroupId(), _user.getUserId());
	}

	@Test
	public void testHasPermission() throws Exception {
		_kbArticle = _kbArticleLocalService.addKBArticle(
			null, _user.getUserId(),
			_classNameLocalService.getClassNameId(
				KBFolderConstants.getClassName()),
			KBFolderConstants.DEFAULT_PARENT_FOLDER_ID,
			StringUtil.randomString(), StringUtil.randomString(),
			StringUtil.randomString(), StringUtil.randomString(), null,
			StringPool.BLANK, RandomTestUtil.nextDate(), null, null, null,
			_serviceContext);

		long classNameId = _classNameLocalService.getClassNameId(
			KBArticle.class);

		KBComment kbComment = _kbCommentLocalService.addKBComment(
			_user.getUserId(), classNameId, _kbArticle.getResourcePrimKey(),
			StringUtil.randomString(), _serviceContext);

		_kbCommentLocalService.updateKBComment(
			kbComment.getKbCommentId(), classNameId,
			_kbArticle.getResourcePrimKey(), StringUtil.randomString(),
			KBCommentConstants.STATUS_IN_PROGRESS, _serviceContext);

		List<SocialActivity> socialActivities = _getActivities(kbComment);

		SocialActivity socialActivity1 = socialActivities.get(0);

		_assertHasPermission(true, socialActivity1, _getGuestUser());

		SocialActivity socialActivity2 = socialActivities.get(1);

		_assertHasPermission(true, socialActivity2, _getGuestUser());

		RoleTestUtil.removeResourcePermission(
			RoleConstants.GUEST, KBArticle.class.getName(),
			ResourceConstants.SCOPE_INDIVIDUAL,
			String.valueOf(_kbArticle.getResourcePrimKey()), ActionKeys.VIEW);

		_assertHasPermission(false, socialActivity1, _getGuestUser());
		_assertHasPermission(false, socialActivity2, _getGuestUser());
		_assertHasPermission(true, socialActivity1, _groupUser);
		_assertHasPermission(true, socialActivity2, _groupUser);

		Assert.assertEquals(
			socialActivities.toString(), 2, socialActivities.size());
	}

	@Test
	public void testHasPermissionWithKBTemplate() throws Exception {
		_kbTemplate = _kbTemplateLocalService.addKBTemplate(
			_user.getUserId(), StringUtil.randomString(),
			StringUtil.randomString(), _serviceContext);

		KBComment kbComment = _kbCommentLocalService.addKBComment(
			_user.getUserId(),
			_classNameLocalService.getClassNameId(KBTemplate.class),
			_kbTemplate.getKbTemplateId(), StringUtil.randomString(),
			_serviceContext);

		List<SocialActivity> socialActivities = _getActivities(kbComment);

		SocialActivity socialActivity = socialActivities.get(0);

		_assertHasPermission(true, socialActivity, _getGuestUser());

		RoleTestUtil.removeResourcePermission(
			RoleConstants.GUEST, KBTemplate.class.getName(),
			ResourceConstants.SCOPE_INDIVIDUAL,
			String.valueOf(_kbTemplate.getKbTemplateId()), ActionKeys.VIEW);

		_assertHasPermission(false, socialActivity, _getGuestUser());
		_assertHasPermission(true, socialActivity, _groupUser);

		Assert.assertEquals(
			socialActivities.toString(), 1, socialActivities.size());
	}

	private void _assertHasPermission(
			boolean expected, SocialActivity socialActivity, User user)
		throws Exception {

		Assert.assertEquals(
			expected,
			_socialActivityInterpreter.hasPermission(
				PermissionCheckerFactoryUtil.create(user), socialActivity,
				ActionKeys.VIEW, _serviceContext));
	}

	private List<SocialActivity> _getActivities(KBComment kbComment) {
		return _socialActivityLocalService.getActivities(
			0, KBComment.class.getName(), kbComment.getKbCommentId(),
			QueryUtil.ALL_POS, QueryUtil.ALL_POS);
	}

	private User _getGuestUser() throws Exception {
		return _userLocalService.getGuestUser(_group.getCompanyId());
	}

	@Inject
	private ClassNameLocalService _classNameLocalService;

	@DeleteAfterTestRun
	private Group _group;

	@DeleteAfterTestRun
	private User _groupUser;

	@DeleteAfterTestRun
	private KBArticle _kbArticle;

	@Inject
	private KBArticleLocalService _kbArticleLocalService;

	@Inject
	private KBCommentLocalService _kbCommentLocalService;

	@DeleteAfterTestRun
	private KBTemplate _kbTemplate;

	@Inject
	private KBTemplateLocalService _kbTemplateLocalService;

	private ServiceContext _serviceContext;

	@Inject(
		filter = "jakarta.portlet.name=" + KBPortletKeys.KNOWLEDGE_BASE_ADMIN
	)
	private SocialActivityInterpreter _socialActivityInterpreter;

	@Inject
	private SocialActivityLocalService _socialActivityLocalService;

	@DeleteAfterTestRun
	private User _user;

	@Inject
	private UserLocalService _userLocalService;

}