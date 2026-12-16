/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.document.library.internal.exportimport.data.handler.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.document.library.kernel.model.DLFolderConstants;
import com.liferay.document.library.kernel.service.DLAppLocalService;
import com.liferay.exportimport.kernel.lar.ExportImportThreadLocal;
import com.liferay.exportimport.kernel.lar.PortletDataException;
import com.liferay.exportimport.test.util.lar.BaseStagedModelDataHandlerTestCase;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Repository;
import com.liferay.portal.kernel.model.RepositoryEntry;
import com.liferay.portal.kernel.model.ResourceConstants;
import com.liferay.portal.kernel.model.StagedModel;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.role.RoleConstants;
import com.liferay.portal.kernel.repository.model.Folder;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.service.RepositoryEntryLocalServiceUtil;
import com.liferay.portal.kernel.service.RepositoryLocalServiceUtil;
import com.liferay.portal.kernel.service.RoleLocalServiceUtil;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.test.TestInfo;
import com.liferay.portal.kernel.test.context.ContextUserReplace;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.RoleTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.util.PortalUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.UnicodeProperties;
import com.liferay.portal.kernel.util.UnicodePropertiesBuilder;
import com.liferay.portal.repository.liferayrepository.LiferayRepository;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portlet.documentlibrary.constants.DLConstants;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;

import java.io.OutputStream;

import java.net.InetSocketAddress;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.After;
import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author Máté Thurzó
 */
@RunWith(Arquillian.class)
public class RepositoryStagedModelDataHandlerTest
	extends BaseStagedModelDataHandlerTestCase {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@After
	@Override
	public void tearDown() throws Exception {
		super.tearDown();

		if (_httpServer != null) {
			_httpServer.stop(0);
		}
	}

	@Test
	@TestInfo("LPD-122129")
	public void testImportStagedModel() throws Exception {
		boolean portletImportInProcess =
			ExportImportThreadLocal.isPortletImportInProcess();

		ExportImportThreadLocal.setPortletImportInProcess(true);

		try {
			_testImportStagedModelWithExternalRepository();
			_testImportStagedModelWithoutPermission();
		}
		finally {
			ExportImportThreadLocal.setPortletImportInProcess(
				portletImportInProcess);
		}
	}

	@Override
	protected Map<String, List<StagedModel>> addDependentStagedModelsMap(
			Group group)
		throws Exception {

		Map<String, List<StagedModel>> dependentStagedModelsMap =
			new HashMap<>();

		long classNameId = PortalUtil.getClassNameId(
			LiferayRepository.class.getName());

		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(
				group.getGroupId(), TestPropsValues.getUserId());

		Folder mountFolder = _dlAppLocalService.addFolder(
			null, TestPropsValues.getUserId(), group.getGroupId(),
			DLFolderConstants.DEFAULT_PARENT_FOLDER_ID,
			RandomTestUtil.randomString(), RandomTestUtil.randomString(),
			serviceContext);

		_repository = RepositoryLocalServiceUtil.addRepository(
			null, TestPropsValues.getUserId(), group.getGroupId(), classNameId,
			mountFolder.getFolderId(), RandomTestUtil.randomString(),
			RandomTestUtil.randomString(), RandomTestUtil.randomString(),
			new UnicodeProperties(), false, serviceContext);

		RepositoryEntry repositoryEntry =
			RepositoryEntryLocalServiceUtil.addRepositoryEntry(
				TestPropsValues.getUserId(), group.getGroupId(),
				_repository.getRepositoryId(), RandomTestUtil.randomString(),
				serviceContext);

		addDependentStagedModel(
			dependentStagedModelsMap, RepositoryEntry.class, repositoryEntry);

		return dependentStagedModelsMap;
	}

	@Override
	protected StagedModel addStagedModel(
			Group group,
			Map<String, List<StagedModel>> dependentStagedModelsMap)
		throws Exception {

		return _repository;
	}

	@Override
	protected StagedModel getStagedModel(String uuid, Group group)
		throws PortalException {

		return RepositoryLocalServiceUtil.getRepositoryByUuidAndGroupId(
			uuid, group.getGroupId());
	}

	@Override
	protected Class<? extends StagedModel> getStagedModelClass() {
		return Repository.class;
	}

	@Override
	protected void validateImport(
			Map<String, List<StagedModel>> dependentStagedModelsMap,
			Group group)
		throws Exception {

		List<StagedModel> dependentStagedModels = dependentStagedModelsMap.get(
			RepositoryEntry.class.getSimpleName());

		RepositoryEntry repositoryEntry =
			(RepositoryEntry)dependentStagedModels.get(0);

		RepositoryEntryLocalServiceUtil.getRepositoryEntryByUuidAndGroupId(
			repositoryEntry.getUuid(), group.getGroupId());

		Assert.assertEquals(
			dependentStagedModels.toString(), 1, dependentStagedModels.size());
	}

	@Override
	protected void validateImportedStagedModel(
			StagedModel stagedModel, StagedModel importedStagedModel)
		throws Exception {

		super.validateImportedStagedModel(stagedModel, importedStagedModel);

		Repository repository = (Repository)stagedModel;
		Repository importedRepository = (Repository)importedStagedModel;

		Assert.assertEquals(repository.getName(), importedRepository.getName());
		Assert.assertEquals(
			repository.getDescription(), importedRepository.getDescription());
	}

	private HttpServer _startHttpServer(String repositoryId) throws Exception {
		String serviceDocument = StringUtil.replace(
			_SERVICE_DOCUMENT, "[$REPOSITORY_ID$]", repositoryId);

		byte[] bytes = serviceDocument.getBytes(StringPool.UTF8);

		HttpServer httpServer = HttpServer.create(
			new InetSocketAddress("127.0.0.1", 0), 0);

		httpServer.createContext(
			"/",
			httpExchange -> {
				Headers headers = httpExchange.getResponseHeaders();

				headers.add("Content-Type", "application/atomsvc+xml");

				httpExchange.sendResponseHeaders(200, bytes.length);

				try (OutputStream outputStream =
						httpExchange.getResponseBody()) {

					outputStream.write(bytes);
				}
			});

		httpServer.start();

		return httpServer;
	}

	private void _testImportStagedModelWithExternalRepository()
		throws Exception {

		String repositoryId = RandomTestUtil.randomString();

		_httpServer = _startHttpServer(repositoryId);

		InetSocketAddress inetSocketAddress = _httpServer.getAddress();

		Repository repository = RepositoryLocalServiceUtil.addRepository(
			null, TestPropsValues.getUserId(), stagingGroup.getGroupId(),
			PortalUtil.getClassNameId(
				"com.liferay.document.library.repository.cmis.internal." +
					"CMISAtomPubRepository"),
			DLFolderConstants.DEFAULT_PARENT_FOLDER_ID,
			RandomTestUtil.randomString(), RandomTestUtil.randomString(),
			RandomTestUtil.randomString(),
			UnicodePropertiesBuilder.put(
				"ATOMPUB_URL",
				"http://127.0.0.1:" + inetSocketAddress.getPort() + "/atom"
			).put(
				"REPOSITORY_ID", repositoryId
			).build(),
			false,
			ServiceContextTestUtil.getServiceContext(
				stagingGroup.getGroupId(), TestPropsValues.getUserId()));

		exportStagedModel(repository);

		try (ContextUserReplace contextUserReplace = new ContextUserReplace(
				UserTestUtil.addUser())) {

			PortletDataException portletDataException = Assert.assertThrows(
				PortletDataException.class,
				() -> importStagedModel(repository));

			Throwable throwable = portletDataException.getCause();

			Assert.assertEquals(
				PrincipalException.MustHavePermission.class,
				throwable.getClass());
		}

		Assert.assertNull(
			RepositoryLocalServiceUtil.fetchRepositoryByUuidAndGroupId(
				repository.getUuid(), liveGroup.getGroupId()));

		User user = UserTestUtil.addUser();

		RoleLocalServiceUtil.addUserRole(
			user.getUserId(),
			RoleTestUtil.addRole(
				RandomTestUtil.randomString(), RoleConstants.TYPE_REGULAR,
				DLConstants.RESOURCE_NAME, ResourceConstants.SCOPE_GROUP,
				String.valueOf(liveGroup.getGroupId()),
				ActionKeys.ADD_REPOSITORY));

		try (ContextUserReplace contextUserReplace = new ContextUserReplace(
				user)) {

			importStagedModel(repository);
		}

		Assert.assertNotNull(
			RepositoryLocalServiceUtil.fetchRepositoryByUuidAndGroupId(
				repository.getUuid(), liveGroup.getGroupId()));

		try (ContextUserReplace contextUserReplace = new ContextUserReplace(
				UserTestUtil.addUser())) {

			importStagedModel(repository);
		}
	}

	private void _testImportStagedModelWithoutPermission() throws Exception {
		addDependentStagedModelsMap(stagingGroup);

		exportStagedModel(_repository);

		try (ContextUserReplace contextUserReplace = new ContextUserReplace(
				UserTestUtil.addUser())) {

			importStagedModel(_repository);
		}

		Assert.assertNotNull(
			RepositoryLocalServiceUtil.fetchRepositoryByUuidAndGroupId(
				_repository.getUuid(), liveGroup.getGroupId()));
	}

	private static final String _SERVICE_DOCUMENT = StringBundler.concat(
		"<?xml version=\"1.0\" encoding=\"utf-8\"?><service ",
		"xmlns=\"http://www.w3.org/2007/app\" ",
		"xmlns:atom=\"http://www.w3.org/2005/Atom\" ",
		"xmlns:cmis=\"http://docs.oasis-open.org/ns/cmis/core/200908/\" ",
		"xmlns:cmisra=\"http://docs.oasis-open.org/ns/cmis/restatom/200908/\">",
		"<workspace><cmisra:repositoryInfo><cmis:repositoryId>",
		"[$REPOSITORY_ID$]</cmis:repositoryId><cmis:repositoryName>",
		"[$REPOSITORY_ID$]</cmis:repositoryName><cmis:vendorName>Liferay",
		"</cmis:vendorName><cmis:productName>Liferay</cmis:productName>",
		"<cmis:productVersion>1</cmis:productVersion><cmis:rootFolderId>root",
		"</cmis:rootFolderId><cmis:capabilities><cmis:capabilityACL>manage",
		"</cmis:capabilityACL><cmis:capabilityAllVersionsSearchable>false",
		"</cmis:capabilityAllVersionsSearchable><cmis:capabilityChanges>none",
		"</cmis:capabilityChanges><cmis:capabilityContentStreamUpdatability>",
		"anytime</cmis:capabilityContentStreamUpdatability>",
		"<cmis:capabilityGetDescendants>true</cmis:capabilityGetDescendants>",
		"<cmis:capabilityGetFolderTree>true</cmis:capabilityGetFolderTree>",
		"<cmis:capabilityJoin>inneronly</cmis:capabilityJoin>",
		"<cmis:capabilityMultifiling>true</cmis:capabilityMultifiling>",
		"<cmis:capabilityPWCSearchable>true</cmis:capabilityPWCSearchable>",
		"<cmis:capabilityPWCUpdatable>true</cmis:capabilityPWCUpdatable>",
		"<cmis:capabilityQuery>bothcombined</cmis:capabilityQuery>",
		"<cmis:capabilityRenditions>none</cmis:capabilityRenditions>",
		"<cmis:capabilityUnfiling>false</cmis:capabilityUnfiling>",
		"<cmis:capabilityVersionSpecificFiling>false",
		"</cmis:capabilityVersionSpecificFiling></cmis:capabilities>",
		"</cmisra:repositoryInfo><atom:title>Liferay</atom:title><collection ",
		"href=\"/atom/root?repositoryId=[$REPOSITORY_ID$]\"><atom:title>Root",
		"</atom:title><accept>application/atom+xml;type=entry</accept>",
		"</collection></workspace></service>");

	@Inject
	private DLAppLocalService _dlAppLocalService;

	private HttpServer _httpServer;
	private Repository _repository;

}