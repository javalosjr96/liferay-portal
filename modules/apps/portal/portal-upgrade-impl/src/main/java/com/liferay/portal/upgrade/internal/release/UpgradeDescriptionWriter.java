/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.upgrade.internal.release;

import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.module.framework.ModuleServiceLifecycle;
import com.liferay.portal.kernel.upgrade.util.UpgradeProcessUtil;
import com.liferay.portal.tools.DBUpgrader;

import java.io.File;
import java.io.IOException;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import java.util.Collections;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author Jorge Avalos
 */
@Component(service = {})
public class UpgradeDescriptionWriter {

	@Activate
	protected void activate() {
		if (!UpgradeProcessUtil.isDescribe()) {
			return;
		}

		File file = DBUpgrader.getUpgradeDescriptionFile();

		Path path = null;

		try {
			File absoluteFile = file.getAbsoluteFile();

			File parentFile = absoluteFile.getParentFile();

			Files.createDirectories(parentFile.toPath());

			JSONObject jsonObject = _upgradeDescriber.describeUpgradePlans(
				Collections.emptySet());

			path = Files.createTempFile(
				parentFile.toPath(), file.getName(), ".tmp");

			String json = jsonObject.toString();

			Files.write(path, json.getBytes(StandardCharsets.UTF_8));

			Files.move(
				path, file.toPath(), StandardCopyOption.ATOMIC_MOVE,
				StandardCopyOption.REPLACE_EXISTING);
		}
		catch (IOException ioException) {
			_log.error(
				"Unable to write the upgrade description to " +
					file.getAbsolutePath(),
				ioException);
		}
		finally {
			if (path != null) {
				try {
					Files.deleteIfExists(path);
				}
				catch (IOException ioException) {
					_log.error(
						"Unable to delete " + path.toAbsolutePath(),
						ioException);
				}
			}
		}
	}

	private static final Log _log = LogFactoryUtil.getLog(
		UpgradeDescriptionWriter.class);

	@Reference(target = ModuleServiceLifecycle.PORTLETS_INITIALIZED)
	private ModuleServiceLifecycle _moduleServiceLifecycle;

	@Reference
	private UpgradeDescriber _upgradeDescriber;

}