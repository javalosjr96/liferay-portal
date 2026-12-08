/**
 * SPDX-FileCopyrightText: (c) 2023 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.upgrade.internal.release.util;

import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.model.Release;
import com.liferay.portal.kernel.service.ReleaseLocalService;
import com.liferay.portal.kernel.util.ArrayUtil;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.upgrade.internal.executor.UpgradeExecutor;
import com.liferay.portal.upgrade.internal.graph.ReleaseGraphManager;
import com.liferay.portal.upgrade.internal.registry.UpgradeInfo;
import com.liferay.portal.upgrade.registry.UpgradeStepRegistrator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.osgi.service.component.runtime.ServiceComponentRuntime;
import org.osgi.service.component.runtime.dto.ComponentDescriptionDTO;

/**
 * @author João Victor Alves
 */
public class ReleaseManagerUtil {

	public static String getFailedModuleMessage(String bundleSymbolicName) {
		return "The upgrade of module " + bundleSymbolicName + " failed";
	}

	public static String getSchemaVersionString(Release release) {
		if ((release != null) &&
			Validator.isNotNull(release.getSchemaVersion())) {

			return release.getSchemaVersion();
		}

		return "0.0.0";
	}

	public static Set<String> getUpgradableBundleSymbolicNames(
		Set<String> bundleSymbolicNames,
		ReleaseLocalService releaseLocalService,
		UpgradeExecutor upgradeExecutor) {

		Set<String> upgradableBundleSymbolicNames = new HashSet<>();

		for (String bundleSymbolicName : bundleSymbolicNames) {
			if (!isUpgradable(
					bundleSymbolicName, releaseLocalService, upgradeExecutor)) {

				continue;
			}

			upgradableBundleSymbolicNames.add(bundleSymbolicName);
		}

		return upgradableBundleSymbolicNames;
	}

	public static List<ComponentDescriptionDTO>
		getUpgradeStepRegistratorComponentDescriptionDTOs(
			ServiceComponentRuntime serviceComponentRuntime) {

		List<ComponentDescriptionDTO> componentDescriptionDTOs =
			new ArrayList<>();

		for (ComponentDescriptionDTO componentDescriptionDTO :
				serviceComponentRuntime.getComponentDescriptionDTOs()) {

			if (!ArrayUtil.contains(
					componentDescriptionDTO.serviceInterfaces,
					UpgradeStepRegistrator.class.getName())) {

				continue;
			}

			componentDescriptionDTOs.add(componentDescriptionDTO);
		}

		return componentDescriptionDTOs;
	}

	public static boolean isUpgradable(
		String bundleSymbolicName, ReleaseLocalService releaseLocalService,
		UpgradeExecutor upgradeExecutor) {

		ReleaseGraphManager releaseGraphManager = null;

		try {
			releaseGraphManager = new ReleaseGraphManager(
				upgradeExecutor.getUpgradeInfos(bundleSymbolicName));
		}
		catch (Throwable throwable) {
			if (_log.isDebugEnabled()) {
				_log.debug(throwable);
			}

			return false;
		}

		List<List<UpgradeInfo>> upgradeInfosList =
			releaseGraphManager.getUpgradeInfosList(
				getSchemaVersionString(
					releaseLocalService.fetchRelease(bundleSymbolicName)));

		if (upgradeInfosList.size() == 1) {
			return true;
		}

		return false;
	}

	private static final Log _log = LogFactoryUtil.getLog(
		ReleaseManagerUtil.class);

}