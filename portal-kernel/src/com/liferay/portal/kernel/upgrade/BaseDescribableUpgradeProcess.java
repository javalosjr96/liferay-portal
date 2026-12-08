/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.kernel.upgrade;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * @author Jorge Avalos
 */
public abstract class BaseDescribableUpgradeProcess
	extends UpgradeProcess implements DescribableUpgradeStep {

	public BaseDescribableUpgradeProcess(List<Map<String, Object>> operations) {
		this(operations, null);
	}

	public BaseDescribableUpgradeProcess(
		List<Map<String, Object>> operations, String upgradeInfo) {

		super(upgradeInfo);

		List<Map<String, Object>> unmodifiableOperations = new ArrayList<>();

		for (Map<String, Object> operation : operations) {
			unmodifiableOperations.add(Collections.unmodifiableMap(operation));
		}

		_operations = Collections.unmodifiableList(unmodifiableOperations);
	}

	@Override
	public List<Map<String, Object>> getOperations() {
		return _operations;
	}

	private final List<Map<String, Object>> _operations;

}