/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.akismet.web.internal.util.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.message.boards.constants.MBCategoryConstants;
import com.liferay.message.boards.model.MBMessage;
import com.liferay.message.boards.service.MBMessageLocalService;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.dao.orm.QueryUtil;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.security.auth.CompanyThreadLocal;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.CompanyTestUtil;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.FrameworkUtil;

/**
 * @author Jorge Avalos
 */
@RunWith(Arquillian.class)
public class ModerationUtilTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Test
	public void testGetMBMessages() throws Exception {
		Class<?> clazz = _getModerationUtilClass();

		Group group = GroupTestUtil.addGroup();

		MBMessage mbMessage = _addDeniedMessage(group);

		Company company = _companyLocalService.getCompany(group.getCompanyId());

		List<MBMessage> mbMessages = _getMBMessages(
			clazz, company.getGroupId());

		Assert.assertTrue(
			mbMessages.toString(), mbMessages.contains(mbMessage));

		int count = _getMBMessagesCount(clazz, company.getGroupId());

		_company = CompanyTestUtil.addCompany();

		User companyUser = UserTestUtil.getAdminUser(_company.getCompanyId());

		Group companyGroup = GroupTestUtil.addGroup(
			_company.getCompanyId(), companyUser.getUserId(), 0);

		MBMessage companyMBMessage = null;

		try (SafeCloseable safeCloseable =
				CompanyThreadLocal.setCompanyIdWithSafeCloseable(
					_company.getCompanyId())) {

			companyMBMessage = _addDeniedMessage(companyGroup);
		}

		mbMessages = _getMBMessages(clazz, company.getGroupId());

		Assert.assertFalse(
			mbMessages.toString(), mbMessages.contains(companyMBMessage));

		Assert.assertEquals(
			count, _getMBMessagesCount(clazz, company.getGroupId()));
	}

	private MBMessage _addDeniedMessage(Group group) throws Exception {
		MBMessage mbMessage = _mbMessageLocalService.addMessage(
			group.getCreatorUserId(), RandomTestUtil.randomString(),
			group.getGroupId(), MBCategoryConstants.DEFAULT_PARENT_CATEGORY_ID,
			RandomTestUtil.randomString(), RandomTestUtil.randomString(),
			"html", Collections.emptyList(), false, 0, false,
			ServiceContextTestUtil.getServiceContext(
				group.getGroupId(), group.getCreatorUserId()));

		return _mbMessageLocalService.updateStatus(
			group.getCreatorUserId(), mbMessage.getMessageId(),
			WorkflowConstants.STATUS_DENIED,
			ServiceContextTestUtil.getServiceContext(
				group.getGroupId(), group.getCreatorUserId()),
			new HashMap<>());
	}

	private List<MBMessage> _getMBMessages(Class<?> clazz, long scopeGroupId) {
		return ReflectionTestUtil.invoke(
			clazz, "getMBMessages",
			new Class<?>[] {long.class, int.class, int.class}, scopeGroupId,
			QueryUtil.ALL_POS, QueryUtil.ALL_POS);
	}

	private int _getMBMessagesCount(Class<?> clazz, long scopeGroupId) {
		return ReflectionTestUtil.invoke(
			clazz, "getMBMessagesCount", new Class<?>[] {long.class},
			scopeGroupId);
	}

	private Class<?> _getModerationUtilClass() throws Exception {
		Bundle testBundle = FrameworkUtil.getBundle(ModerationUtilTest.class);

		BundleContext bundleContext = testBundle.getBundleContext();

		for (Bundle bundle : bundleContext.getBundles()) {
			if (Objects.equals(
					bundle.getSymbolicName(), "com.liferay.akismet.web")) {

				return bundle.loadClass(
					"com.liferay.akismet.web.internal.util.ModerationUtil");
			}
		}

		throw new IllegalStateException(
			"Unable to find bundle \"com.liferay.akismet.web\"");
	}

	@DeleteAfterTestRun
	private Company _company;

	@Inject
	private CompanyLocalService _companyLocalService;

	@Inject
	private MBMessageLocalService _mbMessageLocalService;

}