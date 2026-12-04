/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.upgrade.data.cleanup.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.asset.kernel.service.AssetEntryLocalService;
import com.liferay.changeset.model.ChangesetCollection;
import com.liferay.changeset.service.ChangesetCollectionLocalService;
import com.liferay.changeset.service.ChangesetEntryLocalService;
import com.liferay.dynamic.data.mapping.service.DDMFieldLocalService;
import com.liferay.dynamic.data.mapping.service.DDMStructureLocalService;
import com.liferay.dynamic.data.mapping.service.DDMTemplateLocalService;
import com.liferay.exportimport.kernel.staging.constants.StagingConstants;
import com.liferay.journal.constants.JournalFolderConstants;
import com.liferay.journal.model.JournalArticle;
import com.liferay.journal.test.util.JournalTestUtil;
import com.liferay.message.boards.model.MBDiscussion;
import com.liferay.message.boards.model.MBMessage;
import com.liferay.message.boards.model.MBThread;
import com.liferay.message.boards.service.MBDiscussionLocalService;
import com.liferay.message.boards.service.MBMessageLocalService;
import com.liferay.message.boards.service.MBThreadLocalService;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.cache.CacheRegistryUtil;
import com.liferay.portal.kernel.comment.CommentManagerUtil;
import com.liferay.portal.kernel.dao.orm.EntityCacheUtil;
import com.liferay.portal.kernel.dao.orm.FinderCacheUtil;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.service.ClassNameLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DataGuard;
import com.liferay.portal.kernel.test.util.DataCleanupTestUtil;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.upgrade.data.cleanup.JournalDataCleanupPreupgradeProcess;
import com.liferay.portal.upgrade.data.cleanup.MBDataCleanupPreupgradeProcess;
import com.liferay.ratings.kernel.service.RatingsEntryLocalService;
import com.liferay.ratings.kernel.service.RatingsStatsLocalService;

import java.util.Collections;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author Jorge Avalos
 */
@DataGuard(autoDelete = false, scope = DataGuard.Scope.METHOD)
@RunWith(Arquillian.class)
public class MBDataCleanupPreupgradeProcessTest
	extends MBDataCleanupPreupgradeProcess {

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

		MBMessage mbMessage = _addComment(journalArticle);

		MBDiscussion mbDiscussion =
			_mbDiscussionLocalService.getThreadDiscussion(
				mbMessage.getThreadId());

		_changesetCollection =
			_changesetCollectionLocalService.fetchOrAddChangesetCollection(
				_group.getGroupId(),
				StagingConstants.RANGE_FROM_LAST_PUBLISH_DATE_CHANGESET_NAME);

		_addChangesetEntry(MBDiscussion.class, mbDiscussion.getDiscussionId());
		_addChangesetEntry(MBMessage.class, mbMessage.getMessageId());
		_addChangesetEntry(MBThread.class, mbMessage.getThreadId());

		runSQL(
			"delete from JournalArticle where articleId = '" +
				journalArticle.getArticleId() + "'");

		upgrade(new JournalDataCleanupPreupgradeProcess());

		upgrade();

		CacheRegistryUtil.clear();
		EntityCacheUtil.clearCache();
		FinderCacheUtil.clearCache();

		_assertNoChangesetEntry(
			MBDiscussion.class, mbDiscussion.getDiscussionId());
		_assertNoChangesetEntry(MBMessage.class, mbMessage.getMessageId());
		_assertNoChangesetEntry(MBThread.class, mbMessage.getThreadId());

		Assert.assertNull(
			_mbThreadLocalService.fetchMBThread(mbMessage.getThreadId()));

		_ddmTemplateLocalService.deleteTemplate(
			journalArticle.getDDMTemplate());

		_ddmFieldLocalService.deleteDDMFormValues(journalArticle.getId());

		_ddmStructureLocalService.deleteStructure(
			journalArticle.getDDMStructure());
	}

	@Test
	public void testUpgradeWithLiveComment() throws Exception {
		JournalArticle journalArticle = JournalTestUtil.addArticle(
			_group.getGroupId(),
			JournalFolderConstants.DEFAULT_PARENT_FOLDER_ID,
			Collections.emptyMap());

		MBMessage mbMessage = _addComment(journalArticle);

		_ratingsEntryLocalService.updateEntry(
			TestPropsValues.getUserId(), MBDiscussion.class.getName(),
			mbMessage.getMessageId(), RandomTestUtil.randomDouble(),
			ServiceContextTestUtil.getServiceContext(_group.getGroupId()));

		upgrade();

		CacheRegistryUtil.clear();
		EntityCacheUtil.clearCache();
		FinderCacheUtil.clearCache();

		Assert.assertNotNull(
			_assetEntryLocalService.fetchEntry(
				MBDiscussion.class.getName(), mbMessage.getMessageId()));
		Assert.assertNotNull(
			_ratingsStatsLocalService.fetchStats(
				MBDiscussion.class.getName(), mbMessage.getMessageId()));
	}

	private void _addChangesetEntry(Class<?> clazz, long classPK)
		throws Exception {

		_changesetEntryLocalService.fetchOrAddChangesetEntry(
			_changesetCollection.getChangesetCollectionId(),
			_classNameLocalService.getClassNameId(clazz), classPK);
	}

	private MBMessage _addComment(JournalArticle journalArticle)
		throws Exception {

		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(_group.getGroupId());

		long commentId = CommentManagerUtil.addComment(
			TestPropsValues.getUserId(), _group.getGroupId(),
			JournalArticle.class.getName(), journalArticle.getResourcePrimKey(),
			RandomTestUtil.randomString(), className -> serviceContext);

		return _mbMessageLocalService.getMessage(commentId);
	}

	private void _assertNoChangesetEntry(Class<?> clazz, long classPK) {
		Assert.assertNull(
			_changesetEntryLocalService.fetchChangesetEntry(
				_changesetCollection.getChangesetCollectionId(),
				_classNameLocalService.getClassNameId(clazz), classPK));
	}

	@Inject
	private AssetEntryLocalService _assetEntryLocalService;

	private ChangesetCollection _changesetCollection;

	@Inject
	private ChangesetCollectionLocalService _changesetCollectionLocalService;

	@Inject
	private ChangesetEntryLocalService _changesetEntryLocalService;

	@Inject
	private ClassNameLocalService _classNameLocalService;

	private SafeCloseable _classNamesSavepointSafeCloseable;

	@Inject
	private DDMFieldLocalService _ddmFieldLocalService;

	@Inject
	private DDMStructureLocalService _ddmStructureLocalService;

	@Inject
	private DDMTemplateLocalService _ddmTemplateLocalService;

	private Group _group;

	@Inject
	private MBDiscussionLocalService _mbDiscussionLocalService;

	@Inject
	private MBMessageLocalService _mbMessageLocalService;

	@Inject
	private MBThreadLocalService _mbThreadLocalService;

	@Inject
	private RatingsEntryLocalService _ratingsEntryLocalService;

	@Inject
	private RatingsStatsLocalService _ratingsStatsLocalService;

}