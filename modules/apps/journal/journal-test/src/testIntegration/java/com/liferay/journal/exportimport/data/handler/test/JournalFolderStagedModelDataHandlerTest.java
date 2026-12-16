/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.journal.exportimport.data.handler.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.depot.constants.DepotConstants;
import com.liferay.depot.model.DepotEntry;
import com.liferay.depot.service.DepotEntryGroupRelLocalServiceUtil;
import com.liferay.depot.service.DepotEntryLocalServiceUtil;
import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.dynamic.data.mapping.service.DDMStructureLocalServiceUtil;
import com.liferay.dynamic.data.mapping.test.util.DDMStructureTestUtil;
import com.liferay.exportimport.kernel.lar.ExportImportThreadLocal;
import com.liferay.exportimport.kernel.lar.StagedModelDataHandlerUtil;
import com.liferay.exportimport.test.util.lar.BaseStagedModelDataHandlerTestCase;
import com.liferay.journal.constants.JournalFolderConstants;
import com.liferay.journal.model.JournalArticle;
import com.liferay.journal.model.JournalFolder;
import com.liferay.journal.service.JournalFolderLocalServiceUtil;
import com.liferay.journal.test.util.JournalTestUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.StagedModel;
import com.liferay.portal.kernel.service.GroupLocalServiceUtil;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.DateTestUtil;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.util.ArrayUtil;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.ListUtil;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.SetUtil;
import com.liferay.portal.kernel.xml.Element;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author Daniel Kocsis
 */
@RunWith(Arquillian.class)
public class JournalFolderStagedModelDataHandlerTest
	extends BaseStagedModelDataHandlerTestCase {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Test
	public void testDoubleExportImport() throws Exception {
		Map<String, List<StagedModel>> dependentStagedModelsMap =
			addDependentStagedModelsMap(stagingGroup);

		StagedModel stagedModel = addStagedModel(
			stagingGroup, dependentStagedModelsMap);

		ExportImportThreadLocal.setPortletImportInProcess(true);

		try {
			exportImportStagedModel(stagedModel);
		}
		finally {
			ExportImportThreadLocal.setPortletImportInProcess(false);
		}

		StagedModel importedStagedModel = getStagedModel(
			stagedModel.getUuid(), liveGroup);

		Assert.assertNotNull(importedStagedModel);

		ExportImportThreadLocal.setPortletImportInProcess(true);

		try {
			exportImportStagedModel(stagedModel);
		}
		finally {
			ExportImportThreadLocal.setPortletImportInProcess(false);
		}

		importedStagedModel = getStagedModel(stagedModel.getUuid(), liveGroup);

		Assert.assertNotNull(importedStagedModel);
	}

	@Test
	public void testImportFolderDDMStructures() throws Exception {
		_parentGroup = GroupTestUtil.addGroup();

		_childGroup = GroupTestUtil.addGroup(_parentGroup.getGroupId());

		_depotEntry = DepotEntryLocalServiceUtil.addDepotEntry(
			HashMapBuilder.put(
				LocaleUtil.getDefault(), RandomTestUtil.randomString()
			).build(),
			HashMapBuilder.put(
				LocaleUtil.getDefault(), RandomTestUtil.randomString()
			).build(),
			DepotConstants.TYPE_ASSET_LIBRARY,
			ServiceContextTestUtil.getServiceContext());

		DepotEntryGroupRelLocalServiceUtil.addDepotEntryGroupRel(
			_depotEntry.getDepotEntryId(), _childGroup.getGroupId());

		Group companyGroup = GroupLocalServiceUtil.getCompanyGroup(
			TestPropsValues.getCompanyId());

		DDMStructure companyDDMStructure = DDMStructureTestUtil.addStructure(
			companyGroup.getGroupId(), JournalArticle.class.getName());

		DDMStructure depotDDMStructure = DDMStructureTestUtil.addStructure(
			_depotEntry.getGroupId(), JournalArticle.class.getName());
		DDMStructure parentDDMStructure = DDMStructureTestUtil.addStructure(
			_parentGroup.getGroupId(), JournalArticle.class.getName());

		JournalFolder folder = _addFolder(
			companyDDMStructure.getStructureId(),
			depotDDMStructure.getStructureId(),
			parentDDMStructure.getStructureId());

		exportStagedModel(folder);

		try (SafeCloseable safeCloseable = initImportWithSafeCloseable(
				stagingGroup, _childGroup)) {

			StagedModelDataHandlerUtil.importStagedModel(
				portletDataContext, readExportedStagedModel(folder));
		}

		_assertDDMStructureIds(
			new long[] {
				companyDDMStructure.getStructureId(),
				depotDDMStructure.getStructureId(),
				parentDDMStructure.getStructureId()
			},
			folder, _childGroup);
	}

	@Test
	public void testImportFolderDDMStructuresWithOtherGroup() throws Exception {
		_testImportFolderDDMStructures(Collections.emptyMap());
	}

	@Test
	public void testImportFolderDDMStructuresWithOtherStagingGroup()
		throws Exception {

		_otherGroup = GroupTestUtil.addGroup();

		GroupTestUtil.enableLocalStaging(_otherGroup);

		Group otherStagingGroup = _otherGroup.getStagingGroup();

		DDMStructure otherDDMStructure = DDMStructureTestUtil.addStructure(
			otherStagingGroup.getGroupId(), JournalArticle.class.getName());

		_testImportFolderDDMStructuresWithStagingSite(
			otherDDMStructure.getStructureId());
	}

	@Test
	public void testImportFolderDDMStructuresWithPreloadedReference()
		throws Exception {

		_testImportFolderDDMStructures(
			HashMapBuilder.put(
				"preloaded", Boolean.TRUE.toString()
			).put(
				"uuid", RandomTestUtil.randomString()
			).build());
	}

	@Test
	public void testImportFolderDDMStructuresWithStagingSite()
		throws Exception {

		_testImportFolderDDMStructuresWithStagingSite();
	}

	@Test
	public void testImportFolderDDMStructuresWithUnknownUuid()
		throws Exception {

		_testImportFolderDDMStructures(
			HashMapBuilder.put(
				"uuid", RandomTestUtil.randomString()
			).build());
	}

	@Override
	protected Map<String, List<StagedModel>> addDependentStagedModelsMap(
			Group group)
		throws Exception {

		Map<String, List<StagedModel>> dependentStagedModelsMap =
			new HashMap<>();

		JournalFolder folder = JournalTestUtil.addFolder(
			group.getGroupId(), RandomTestUtil.randomString());

		addDependentStagedModel(
			dependentStagedModelsMap, JournalFolder.class, folder);

		return dependentStagedModelsMap;
	}

	@Override
	protected StagedModel addStagedModel(
			Group group,
			Map<String, List<StagedModel>> dependentStagedModelsMap)
		throws Exception {

		List<StagedModel> dependentStagedModels = dependentStagedModelsMap.get(
			JournalFolder.class.getSimpleName());

		JournalFolder folder = (JournalFolder)dependentStagedModels.get(0);

		return JournalTestUtil.addFolder(
			group.getGroupId(), folder.getFolderId(),
			RandomTestUtil.randomString());
	}

	@Override
	protected StagedModel addStagedModelWithExternalReferenceCode(
			Group group, String externalReferenceCode,
			Map<String, List<StagedModel>> dependentStagedModelsMap)
		throws Exception {

		return JournalFolderLocalServiceUtil.addFolder(
			externalReferenceCode, TestPropsValues.getUserId(),
			group.getGroupId(), 0, RandomTestUtil.randomString(),
			RandomTestUtil.randomString(),
			ServiceContextTestUtil.getServiceContext(
				group.getGroupId(), TestPropsValues.getUserId()));
	}

	@Override
	protected StagedModel getStagedModel(String uuid, Group group)
		throws PortalException {

		return JournalFolderLocalServiceUtil.getJournalFolderByUuidAndGroupId(
			uuid, group.getGroupId());
	}

	@Override
	protected Class<? extends StagedModel> getStagedModelClass() {
		return JournalFolder.class;
	}

	@Override
	protected void validateImport(
			Map<String, List<StagedModel>> dependentStagedModelsMap,
			Group group)
		throws Exception {

		List<StagedModel> dependentStagedModels = dependentStagedModelsMap.get(
			JournalFolder.class.getSimpleName());

		JournalFolder folder = (JournalFolder)dependentStagedModels.get(0);

		JournalFolderLocalServiceUtil.getJournalFolderByUuidAndGroupId(
			folder.getUuid(), group.getGroupId());

		Assert.assertEquals(
			dependentStagedModels.toString(), 1, dependentStagedModels.size());
	}

	@Override
	protected void validateImportedStagedModel(
			StagedModel stagedModel, StagedModel importedStagedModel)
		throws Exception {

		DateTestUtil.assertEquals(
			stagedModel.getCreateDate(), importedStagedModel.getCreateDate());

		Assert.assertEquals(
			stagedModel.getUuid(), importedStagedModel.getUuid());

		JournalFolder folder = (JournalFolder)stagedModel;
		JournalFolder importedFolder = (JournalFolder)importedStagedModel;

		Assert.assertEquals(
			folder.getExternalReferenceCode(),
			importedFolder.getExternalReferenceCode());
		Assert.assertEquals(folder.getName(), importedFolder.getName());
		Assert.assertEquals(
			folder.getDescription(), importedFolder.getDescription());
	}

	private JournalFolder _addFolder(long... ddmStructureIds) throws Exception {
		JournalFolder folder = JournalTestUtil.addFolder(
			stagingGroup.getGroupId(), RandomTestUtil.randomString());

		return JournalFolderLocalServiceUtil.updateFolder(
			TestPropsValues.getUserId(), stagingGroup.getGroupId(),
			folder.getFolderId(), folder.getParentFolderId(), folder.getName(),
			folder.getDescription(), ddmStructureIds,
			JournalFolderConstants.RESTRICTION_TYPE_DDM_STRUCTURES_AND_WORKFLOW,
			false,
			ServiceContextTestUtil.getServiceContext(
				stagingGroup.getGroupId(), TestPropsValues.getUserId()));
	}

	private void _assertDDMStructureIds(
			long[] ddmStructureIds, JournalFolder folder, Group group)
		throws Exception {

		JournalFolder importedFolder =
			JournalFolderLocalServiceUtil.getJournalFolderByUuidAndGroupId(
				folder.getUuid(), group.getGroupId());

		Assert.assertEquals(
			SetUtil.fromArray(ddmStructureIds),
			SetUtil.fromArray(
				ListUtil.toLongArray(
					JournalFolderLocalServiceUtil.getDDMStructures(
						new long[0], importedFolder.getFolderId(),
						JournalFolderConstants.
							RESTRICTION_TYPE_DDM_STRUCTURES_AND_WORKFLOW),
					DDMStructure::getStructureId)));
	}

	private void _testImportFolderDDMStructures(
			Map<String, String> referenceAttributes)
		throws Exception {

		_otherGroup = GroupTestUtil.addGroup();

		DDMStructure ddmStructure = DDMStructureTestUtil.addStructure(
			stagingGroup.getGroupId(), JournalArticle.class.getName());
		DDMStructure otherDDMStructure = DDMStructureTestUtil.addStructure(
			_otherGroup.getGroupId(), JournalArticle.class.getName());

		JournalFolder folder = _addFolder(
			ddmStructure.getStructureId(), otherDDMStructure.getStructureId());

		exportStagedModel(folder);

		try (SafeCloseable safeCloseable = initImportWithSafeCloseable()) {
			Element referenceElement = portletDataContext.getReferenceElement(
				folder, DDMStructure.class.getName(),
				otherDDMStructure.getStructureId());

			for (Map.Entry<String, String> entry :
					referenceAttributes.entrySet()) {

				referenceElement.addAttribute(entry.getKey(), entry.getValue());
			}

			StagedModelDataHandlerUtil.importStagedModel(
				portletDataContext, readExportedStagedModel(folder));
		}

		DDMStructure importedDDMStructure =
			DDMStructureLocalServiceUtil.getDDMStructureByUuidAndGroupId(
				ddmStructure.getUuid(), liveGroup.getGroupId());

		_assertDDMStructureIds(
			new long[] {importedDDMStructure.getStructureId()}, folder,
			liveGroup);
	}

	private void _testImportFolderDDMStructuresWithStagingSite(
			long... otherDDMStructureIds)
		throws Exception {

		_stagedGroup = GroupTestUtil.addGroup();

		GroupTestUtil.enableLocalStaging(_stagedGroup);

		DDMStructure ddmStructure = DDMStructureTestUtil.addStructure(
			stagingGroup.getGroupId(), JournalArticle.class.getName());

		JournalFolder folder = _addFolder(
			ArrayUtil.append(
				new long[] {ddmStructure.getStructureId()},
				otherDDMStructureIds));

		exportStagedModel(folder);

		try (SafeCloseable safeCloseable = initImportWithSafeCloseable(
				stagingGroup, _stagedGroup)) {

			Map<String, String[]> parameterMap =
				portletDataContext.getParameterMap();

			parameterMap.put(
				"stagingSite", new String[] {Boolean.TRUE.toString()});

			StagedModelDataHandlerUtil.importStagedModel(
				portletDataContext, readExportedStagedModel(folder));
		}

		Group stagedGroupStagingGroup = _stagedGroup.getStagingGroup();

		DDMStructure importedDDMStructure =
			DDMStructureLocalServiceUtil.getDDMStructureByUuidAndGroupId(
				ddmStructure.getUuid(), stagedGroupStagingGroup.getGroupId());

		_assertDDMStructureIds(
			new long[] {importedDDMStructure.getStructureId()}, folder,
			_stagedGroup);
	}

	@DeleteAfterTestRun
	private Group _childGroup;

	@DeleteAfterTestRun
	private DepotEntry _depotEntry;

	@DeleteAfterTestRun
	private Group _otherGroup;

	@DeleteAfterTestRun
	private Group _parentGroup;

	@DeleteAfterTestRun
	private Group _stagedGroup;

}