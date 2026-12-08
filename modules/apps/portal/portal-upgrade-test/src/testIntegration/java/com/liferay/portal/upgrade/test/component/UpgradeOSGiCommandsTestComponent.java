/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.upgrade.test.component;

import com.liferay.portal.upgrade.registry.UpgradeStepRegistrator;

/**
 * @author Jorge Avalos
 */
public class UpgradeOSGiCommandsTestComponent
	implements UpgradeStepRegistrator {

	public static final String ACTIVATION_ERROR_MESSAGE =
		"Unable to activate the test component";

	@Override
	public void register(Registry registry) {
	}

	protected void activate() {
		throw new IllegalStateException(ACTIVATION_ERROR_MESSAGE);
	}

}
