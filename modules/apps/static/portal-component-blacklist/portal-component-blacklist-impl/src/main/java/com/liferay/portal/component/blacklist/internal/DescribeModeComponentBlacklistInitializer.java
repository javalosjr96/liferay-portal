/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.component.blacklist.internal;

import com.liferay.petra.string.StringPool;
import com.liferay.portal.component.blacklist.internal.configuration.ComponentBlacklistConfiguration;
import com.liferay.portal.kernel.upgrade.util.UpgradeProcessUtil;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;

import java.io.IOException;

import org.osgi.service.cm.Configuration;
import org.osgi.service.cm.ConfigurationAdmin;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author Jorge Avalos
 */
@Component(service = {})
public class DescribeModeComponentBlacklistInitializer {

	@Activate
	protected void activate() throws IOException {
		if (!UpgradeProcessUtil.isDescribe()) {
			return;
		}

		Configuration configuration = _configurationAdmin.getConfiguration(
			ComponentBlacklistConfiguration.class.getName(),
			StringPool.QUESTION);

		if (configuration.getProperties() != null) {
			return;
		}

		configuration.update(
			HashMapDictionaryBuilder.<String, Object>put(
				"blacklistComponentNames",
				new String[] {
					"com.liferay.portal.verify.extender.internal.osgi." +
						"commands.VerifyOSGiCommands"
				}
			).build());
	}

	@Reference
	private ConfigurationAdmin _configurationAdmin;

}
