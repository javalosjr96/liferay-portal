/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.upgrade.internal.executor;

import com.liferay.portal.kernel.upgrade.UpgradeStep;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.upgrade.internal.registry.UpgradeInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * @author Jorge Avalos
 */
public class UpgradePlan {

	public UpgradePlan(
		String bundleSymbolicName,
		List<StackTraceElement> releaseCreationSourceStackTraceElements,
		List<UpgradeStep> releaseCreationUpgradeSteps, String schemaVersion,
		Integer state, String targetSchemaVersion, Boolean updateIndexes,
		List<UpgradeInfo> upgradeInfos,
		String upgradeStepRegistratorClassName) {

		_bundleSymbolicName = bundleSymbolicName;
		_releaseCreationSourceStackTraceElements = new ArrayList<>(
			releaseCreationSourceStackTraceElements);
		_releaseCreationUpgradeSteps = new ArrayList<>(
			releaseCreationUpgradeSteps);
		_schemaVersion = schemaVersion;
		_state = state;
		_targetSchemaVersion = targetSchemaVersion;
		_updateIndexes = updateIndexes;
		_upgradeInfos = new ArrayList<>(upgradeInfos);
		_upgradeStepRegistratorClassName = upgradeStepRegistratorClassName;

		_error = null;
	}

	public UpgradePlan(String bundleSymbolicName, Throwable throwable) {
		_bundleSymbolicName = bundleSymbolicName;

		String error = throwable.getMessage();

		if (Validator.isNull(error)) {
			Class<?> clazz = throwable.getClass();

			error = clazz.getName();
		}

		_error = error;

		_releaseCreationSourceStackTraceElements = Collections.emptyList();
		_releaseCreationUpgradeSteps = Collections.emptyList();
		_schemaVersion = null;
		_state = null;
		_targetSchemaVersion = null;
		_updateIndexes = null;
		_upgradeInfos = Collections.emptyList();
		_upgradeStepRegistratorClassName = null;
	}

	public String getBundleSymbolicName() {
		return _bundleSymbolicName;
	}

	public String getError() {
		return _error;
	}

	public List<StackTraceElement>
		getReleaseCreationSourceStackTraceElements() {

		return _releaseCreationSourceStackTraceElements;
	}

	public List<UpgradeStep> getReleaseCreationUpgradeSteps() {
		return _releaseCreationUpgradeSteps;
	}

	public String getSchemaVersion() {
		return _schemaVersion;
	}

	public Integer getState() {
		return _state;
	}

	public String getTargetSchemaVersion() {
		return _targetSchemaVersion;
	}

	public Boolean getUpdateIndexes() {
		return _updateIndexes;
	}

	public List<UpgradeInfo> getUpgradeInfos() {
		return _upgradeInfos;
	}

	public String getUpgradeStepRegistratorClassName() {
		return _upgradeStepRegistratorClassName;
	}

	private final String _bundleSymbolicName;
	private final String _error;
	private final List<StackTraceElement>
		_releaseCreationSourceStackTraceElements;
	private final List<UpgradeStep> _releaseCreationUpgradeSteps;
	private final String _schemaVersion;
	private final Integer _state;
	private final String _targetSchemaVersion;
	private final Boolean _updateIndexes;
	private final List<UpgradeInfo> _upgradeInfos;
	private final String _upgradeStepRegistratorClassName;

}