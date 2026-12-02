/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.upgrade.data.cleanup.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.changeset.model.ChangesetCollection;
import com.liferay.changeset.model.ChangesetEntry;
import com.liferay.changeset.service.ChangesetCollectionLocalService;
import com.liferay.changeset.service.ChangesetEntryLocalService;
import com.liferay.dynamic.data.mapping.service.DDMFieldLocalService;
import com.liferay.dynamic.data.mapping.service.DDMStructureLocalService;
import com.liferay.dynamic.data.mapping.service.DDMTemplateLocalService;
import com.liferay.exportimport.kernel.staging.constants.StagingConstants;
import com.liferay.exportimport.staged.model.repository.StagedModelRepository;
import com.liferay.exportimport.staged.model.repository.StagedModelRepositoryRegistryUtil;
import com.liferay.journal.constants.JournalFolderConstants;
import com.liferay.journal.model.JournalArticle;
import com.liferay.journal.test.util.JournalTestUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.cache.CacheRegistryUtil;
import com.liferay.portal.kernel.comment.CommentManagerUtil;
import com.liferay.portal.kernel.dao.orm.EntityCacheUtil;
import com.liferay.portal.kernel.dao.orm.FinderCacheUtil;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.service.ClassNameLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.util.DataCleanupTestUtil;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.upgrade.data.cleanup.JournalDataCleanupPreupgradeProcess;

import java.util.Collections;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Reproduction probe for LPP-66891. Asserts the defective state on master.
 */
@RunWith(Arquillian.class)
public class JournalCommentChangesetEntryDataCleanupTest
	extends JournalDataCleanupPreupgradeProcess {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Before
	public void setUp() throws Exception {
		_classNamesSavepointSafeCloseable =
			DataCleanupTestUtil.getClassNamesSavepointSafeCloseable();
		_group = GroupTestUtil.addGroup();
	}

	@After
	public void tearDown() throws Exception {
		if (_changesetCollection != null) {
			_changesetCollectionLocalService.deleteChangesetCollection(
				_changesetCollection.getChangesetCollectionId());
		}

		if (_group != null) {
			GroupTestUtil.deleteGroupAndSystemEvent(_group);
		}

		_classNamesSavepointSafeCloseable.close();
	}

	@Test
	public void testUpgrade() throws Exception {
		JournalArticle journalArticle = JournalTestUtil.addArticle(
			_group.getGroupId(),
			JournalFolderConstants.DEFAULT_PARENT_FOLDER_ID,
			Collections.emptyMap());

		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(_group.getGroupId());

		long commentId = CommentManagerUtil.addComment(
			TestPropsValues.getUserId(), _group.getGroupId(),
			JournalArticle.class.getName(), journalArticle.getResourcePrimKey(),
			RandomTestUtil.randomString(), className -> serviceContext);

		_changesetCollection =
			_changesetCollectionLocalService.fetchOrAddChangesetCollection(
				_group.getGroupId(),
				StagingConstants.RANGE_FROM_LAST_PUBLISH_DATE_CHANGESET_NAME);

		long mbMessageClassNameId = _classNameLocalService.getClassNameId(
			"com.liferay.message.boards.model.MBMessage");

		_changesetEntryLocalService.fetchOrAddChangesetEntry(
			_changesetCollection.getChangesetCollectionId(),
			mbMessageClassNameId, commentId);

		runSQL(
			"delete from JournalArticle where articleId = '" +
				journalArticle.getArticleId() + "'");

		upgrade();

		CacheRegistryUtil.clear();
		EntityCacheUtil.clearCache();
		FinderCacheUtil.clearCache();

		Assert.assertNull(CommentManagerUtil.fetchComment(commentId));

		ChangesetEntry changesetEntry =
			_changesetEntryLocalService.fetchChangesetEntry(
				_changesetCollection.getChangesetCollectionId(),
				mbMessageClassNameId, commentId);

		Assert.assertNotNull(changesetEntry);

		StagedModelRepository<?> stagedModelRepository =
			StagedModelRepositoryRegistryUtil.getStagedModelRepository(
				"com.liferay.message.boards.model.MBMessage");

		try {
			stagedModelRepository.getStagedModel(changesetEntry.getClassPK());

			Assert.fail();
		}
		catch (PortalException portalException) {
			Class<?> clazz = portalException.getClass();

			Assert.assertEquals(
				"com.liferay.message.boards.exception.NoSuchMessageException",
				clazz.getName());
		}

		_ddmTemplateLocalService.deleteTemplate(
			journalArticle.getDDMTemplate());

		_ddmFieldLocalService.deleteDDMFormValues(journalArticle.getId());

		_ddmStructureLocalService.deleteStructure(
			journalArticle.getDDMStructure());
	}

	private ChangesetCollection _changesetCollection;

	@Inject
	private ChangesetCollectionLocalService _changesetCollectionLocalService;

	@Inject
	private ChangesetEntryLocalService _changesetEntryLocalService;

	private SafeCloseable _classNamesSavepointSafeCloseable;

	@Inject
	private ClassNameLocalService _classNameLocalService;

	@Inject
	private DDMFieldLocalService _ddmFieldLocalService;

	@Inject
	private DDMStructureLocalService _ddmStructureLocalService;

	@Inject
	private DDMTemplateLocalService _ddmTemplateLocalService;

	private Group _group;

}