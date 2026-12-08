/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.upgrade.internal.release;

import com.liferay.petra.function.UnsafeSupplier;
import com.liferay.petra.string.CharPool;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.configuration.persistence.ConfigurationOverridePropertiesUtil;
import com.liferay.portal.kernel.dao.db.DB;
import com.liferay.portal.kernel.dao.db.DBManagerUtil;
import com.liferay.portal.kernel.dao.db.DBType;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.model.ReleaseConstants;
import com.liferay.portal.kernel.service.ReleaseLocalService;
import com.liferay.portal.kernel.upgrade.UpgradeStep;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.ReleaseInfo;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.kernel.xml.Document;
import com.liferay.portal.kernel.xml.Element;
import com.liferay.portal.kernel.xml.SAXReaderUtil;
import com.liferay.portal.upgrade.internal.executor.UpgradeExecutor;
import com.liferay.portal.upgrade.internal.executor.UpgradePlan;
import com.liferay.portal.upgrade.internal.graph.ReleaseGraphManager;
import com.liferay.portal.upgrade.internal.registry.UpgradeInfo;
import com.liferay.portal.upgrade.internal.registry.UpgradeStepRegistry;
import com.liferay.portal.upgrade.internal.release.util.ReleaseManagerUtil;
import com.liferay.portal.upgrade.registry.UpgradeStepRegistrator;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import java.net.URL;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Dictionary;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.Constants;
import org.osgi.framework.dto.BundleDTO;
import org.osgi.service.cm.Configuration;
import org.osgi.service.cm.ConfigurationAdmin;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.runtime.ServiceComponentRuntime;
import org.osgi.service.component.runtime.dto.ComponentConfigurationDTO;
import org.osgi.service.component.runtime.dto.ComponentDescriptionDTO;
import org.osgi.service.component.runtime.dto.UnsatisfiedReferenceDTO;

/**
 * @author Luis Ortiz
 */
@Component(service = UpgradeDescriber.class)
public class UpgradeDescriber {

	public JSONObject describe(Set<String> bundleSymbolicNames, boolean full) {
		return _getJSONObject(
			full, _getGapsJSONObject(bundleSymbolicNames),
			_getModulesJSONArray(bundleSymbolicNames, full));
	}

	public JSONObject describeUpgradePlans(Set<String> bundleSymbolicNames) {
		return _getJSONObject(
			false, _getGapsJSONObject(bundleSymbolicNames),
			_getUpgradePlansJSONArray(bundleSymbolicNames));
	}

	@Activate
	protected void activate(BundleContext bundleContext) {
		_bundleContext = bundleContext;
	}

	private JSONArray _getBlacklistedBundlesJSONArray(
			Set<String> bundleSymbolicNames)
		throws Exception {

		JSONArray jsonArray = JSONUtil.putAll();

		for (String blacklistBundleSymbolicName :
				new TreeSet<>(
					_getConfigurationValues(
						"blacklistBundleSymbolicNames",
						_BUNDLE_BLACKLIST_CONFIGURATION_PID))) {

			if (_isExcluded(blacklistBundleSymbolicName, bundleSymbolicNames)) {
				continue;
			}

			jsonArray.put(
				JSONUtil.put(
					"bundleSymbolicName", blacklistBundleSymbolicName
				).put(
					"configurationPid", _BUNDLE_BLACKLIST_CONFIGURATION_PID
				));
		}

		return jsonArray;
	}

	private JSONArray _getBlacklistedRegistratorsJSONArray(
			Set<String> bundleSymbolicNames)
		throws Exception {

		Set<String> blacklistComponentNames = _getConfigurationValues(
			"blacklistComponentNames", _COMPONENT_BLACKLIST_CONFIGURATION_PID);

		Map<String, JSONObject> jsonObjects = new TreeMap<>();

		for (ComponentDescriptionDTO componentDescriptionDTO :
				ReleaseManagerUtil.
					getUpgradeStepRegistratorComponentDescriptionDTOs(
						_serviceComponentRuntime)) {

			BundleDTO bundleDTO = componentDescriptionDTO.bundle;

			String bundleSymbolicName = bundleDTO.symbolicName;

			if (_isExcluded(bundleSymbolicName, bundleSymbolicNames) ||
				!blacklistComponentNames.contains(
					componentDescriptionDTO.name) ||
				_serviceComponentRuntime.isComponentEnabled(
					componentDescriptionDTO)) {

				continue;
			}

			jsonObjects.put(
				StringBundler.concat(
					bundleSymbolicName, StringPool.POUND, bundleDTO.id,
					StringPool.POUND, componentDescriptionDTO.name),
				JSONUtil.put(
					"bundleSymbolicName", bundleSymbolicName
				).put(
					"configurationPid", _COMPONENT_BLACKLIST_CONFIGURATION_PID
				).put(
					"registratorClassName",
					componentDescriptionDTO.implementationClass
				));
		}

		return _toJSONArray(jsonObjects.values());
	}

	private Object _getBundleStateLabel(int state) {
		if (state == Bundle.INSTALLED) {
			return "INSTALLED";
		}

		if (state == Bundle.RESOLVED) {
			return "RESOLVED";
		}

		if (state == Bundle.STARTING) {
			return "STARTING";
		}

		if (state == Bundle.STOPPING) {
			return "STOPPING";
		}

		return _NULL;
	}

	private String _getClassName(UpgradeStep upgradeStep) {
		Class<?> clazz = upgradeStep.getClass();

		if (!clazz.isAnonymousClass()) {
			return clazz.getName();
		}

		Method enclosingMethod = clazz.getEnclosingMethod();

		if ((enclosingMethod == null) ||
			!Modifier.isStatic(enclosingMethod.getModifiers())) {

			return clazz.getName();
		}

		Class<?> enclosingClass = clazz.getEnclosingClass();

		return StringBundler.concat(
			enclosingClass.getName(), StringPool.POUND,
			enclosingMethod.getName());
	}

	private List<Element> _getComponentElements(Element element) {
		if (Objects.equals(element.getName(), "component")) {
			return Collections.singletonList(element);
		}

		List<Element> componentElements = new ArrayList<>();

		for (Element childElement : element.elements()) {
			componentElements.addAll(_getComponentElements(childElement));
		}

		return componentElements;
	}

	private Set<String> _getConfigurationValues(String key, String pid)
		throws Exception {

		Object value = null;

		Map<String, Object> overrideProperties =
			ConfigurationOverridePropertiesUtil.getOverrideProperties(pid);

		if (overrideProperties != null) {
			value = overrideProperties.get(key);
		}

		if (value == null) {
			Configuration[] configurations =
				_configurationAdmin.listConfigurations(
					StringBundler.concat(
						StringPool.OPEN_PARENTHESIS, Constants.SERVICE_PID,
						StringPool.EQUAL, pid, StringPool.CLOSE_PARENTHESIS));

			if (configurations != null) {
				Configuration configuration = configurations[0];

				Dictionary<String, Object> properties =
					configuration.getProperties();

				if (properties != null) {
					value = properties.get(key);
				}
			}
		}

		Set<String> values = new TreeSet<>();

		if (value instanceof Collection) {
			for (Object element : (Collection<?>)value) {
				values.add(String.valueOf(element));
			}
		}
		else if (value instanceof String) {
			values.addAll(
				Arrays.asList(StringUtil.split((String)value, CharPool.PIPE)));
		}
		else if (value != null) {
			values.addAll(Arrays.asList(GetterUtil.getStringValues(value)));
		}

		values.remove(StringPool.BLANK);

		return values;
	}

	private JSONArray _getEdgesJSONArray(
		List<UpgradeInfo> upgradeInfos,
		String upgradeStepRegistratorClassName) {

		JSONArray jsonArray = JSONUtil.putAll();

		for (UpgradeInfo upgradeInfo : upgradeInfos) {
			Object origin = _NULL;

			if (upgradeInfo.isInitialization()) {
				origin = "initialization";
			}

			jsonArray.put(
				JSONUtil.put(
					"fromSchemaVersion",
					upgradeInfo.getFromSchemaVersionString()
				).put(
					"origin", origin
				).put(
					"registratorClassName", upgradeStepRegistratorClassName
				).put(
					"steps",
					_getStepsJSONArray(
						upgradeInfo.getSourceStackTraceElements(),
						upgradeInfo.getUpgradeSteps())
				).put(
					"toSchemaVersion", upgradeInfo.getToSchemaVersionString()
				));
		}

		return jsonArray;
	}

	private Object _getGapsListObject(
		String name, UnsafeSupplier<JSONArray, Exception> unsafeSupplier) {

		try {
			return unsafeSupplier.get();
		}
		catch (Exception exception) {
			if (_log.isWarnEnabled()) {
				_log.warn("Unable to list the " + name, exception);
			}

			return _NULL;
		}
	}

	private JSONObject _getGapsJSONObject(Set<String> bundleSymbolicNames) {
		return JSONUtil.put(
			"blacklistedBundles",
			_getGapsListObject(
				"blacklisted bundles",
				() -> _getBlacklistedBundlesJSONArray(bundleSymbolicNames))
		).put(
			"blacklistedRegistrators",
			_getGapsListObject(
				"blacklisted registrators",
				() -> _getBlacklistedRegistratorsJSONArray(bundleSymbolicNames))
		).put(
			"inactiveBundles",
			_getGapsListObject(
				"inactive bundles",
				() -> _getInactiveBundlesJSONArray(bundleSymbolicNames))
		).put(
			"unclaimedReleases", _NULL
		).put(
			"unsatisfiedRegistrators",
			_getGapsListObject(
				"unsatisfied registrators",
				() -> _getUnsatisfiedRegistratorsJSONArray(bundleSymbolicNames))
		);
	}

	private JSONArray _getInactiveBundlesJSONArray(
		Set<String> bundleSymbolicNames) {

		Map<String, JSONObject> jsonObjects = new TreeMap<>();

		for (Bundle bundle : _bundleContext.getBundles()) {
			String bundleSymbolicName = bundle.getSymbolicName();

			if ((bundle.getState() == Bundle.ACTIVE) ||
				(bundle.getState() == Bundle.UNINSTALLED) ||
				_isExcluded(bundleSymbolicName, bundleSymbolicNames)) {

				continue;
			}

			Dictionary<String, String> headers = bundle.getHeaders(
				StringPool.BLANK);

			String serviceComponent = headers.get("Service-Component");

			if ((headers.get(Constants.FRAGMENT_HOST) != null) ||
				Validator.isNull(serviceComponent)) {

				continue;
			}

			JSONObject jsonObject = JSONUtil.put(
				"bundleSymbolicName", bundleSymbolicName
			).put(
				"state", _getBundleStateLabel(bundle.getState())
			);

			try {
				List<String> registratorClassNames = _getRegistratorClassNames(
					bundle, serviceComponent);

				if (registratorClassNames.isEmpty()) {
					continue;
				}

				jsonObject.put(
					"registratorClassNames",
					JSONFactoryUtil.createJSONArray(registratorClassNames));
			}
			catch (Exception exception) {
				if (_log.isWarnEnabled()) {
					_log.warn(
						"Unable to read the components of bundle " +
							bundleSymbolicName,
						exception);
				}

				jsonObject.put(
					"error", exception.toString()
				).put(
					"registratorClassNames", _NULL
				);
			}

			jsonObjects.put(
				bundleSymbolicName + StringPool.POUND + bundle.getBundleId(),
				jsonObject);
		}

		return _toJSONArray(jsonObjects.values());
	}

	private JSONObject _getJSONObject(
		boolean full, JSONObject gapsJSONObject, JSONArray modulesJSONArray) {

		Instant instant = Instant.now();

		JSONObject jsonObject = JSONUtil.put(
			"description",
			StringBundler.concat(
				"upgrade:describe output: for each module, the Release_ ",
				"version it starts from, the upgrade edges and steps that ",
				"would run, and its schema at the end. Rules: schema versions ",
				"are opaque strings, never compare or sort them. In pending ",
				"mode 'edges' is the plan in execution order; in full mode it ",
				"is every registered edge, a set and not a path. 'steps' is ",
				"ordered: 'position' is the execution order after pre and ",
				"post steps are flattened. 'customChange' means the step's ",
				"effect is unknown, not that it changes nothing; 'noop' means ",
				"it changes nothing. 'unclaimedReleases' is advisory. null ",
				"means not computed in this mode or not applicable; [] means ",
				"none. A module that cannot be described has only ",
				"'bundleSymbolicName' and 'error'. All SQL is Liferay's ",
				"generic SQL; 'types' maps its column types to each database.")
		).put(
			"formatVersion", 1
		).put(
			"gaps", gapsJSONObject
		).put(
			"modules", modulesJSONArray
		).put(
			"runtime",
			JSONUtil.put(
				"buildNumber", ReleaseInfo.getBuildNumber()
			).put(
				"kind", "portal"
			)
		).put(
			"timestamp",
			DateTimeFormatter.ISO_INSTANT.format(
				instant.truncatedTo(ChronoUnit.SECONDS))
		).put(
			"types", _NULL
		).put(
			"uniqueIndexDuplicates", _NULL
		);

		if (full) {
			return jsonObject.put(
				"database", _NULL
			).put(
				"mode", "full"
			).put(
				"releaseChanges", _NULL
			);
		}

		DB db = DBManagerUtil.getDB();

		DBType dbType = db.getDBType();

		return jsonObject.put(
			"database", JSONUtil.put("dbType", dbType.getName())
		).put(
			"mode", "pending"
		).put(
			"releaseChanges", JSONUtil.putAll()
		);
	}

	private JSONObject _getModuleJSONObject(
		String bundleSymbolicName, boolean full) {

		UpgradeStepRegistry upgradeStepRegistry =
			_upgradeExecutor.getUpgradeStepRegistry(bundleSymbolicName);

		if (!full) {
			return _getModuleJSONObject(
				_upgradeExecutor.createUpgradePlan(
					_releaseLocalService.fetchRelease(bundleSymbolicName),
					upgradeStepRegistry));
		}

		List<UpgradeInfo> upgradeInfos = upgradeStepRegistry.getUpgradeInfos();

		ReleaseGraphManager releaseGraphManager = new ReleaseGraphManager(
			upgradeInfos);

		List<String> endVertices = releaseGraphManager.getEndVertices();

		String targetSchemaVersion = null;

		if (endVertices.size() == 1) {
			targetSchemaVersion = endVertices.get(0);
		}

		return _getModuleJSONObject(
			new UpgradePlan(
				bundleSymbolicName,
				upgradeStepRegistry.
					getReleaseCreationSourceStackTraceElements(),
				upgradeStepRegistry.getReleaseCreationUpgradeSteps(), null,
				null, targetSchemaVersion, null, upgradeInfos,
				upgradeStepRegistry.getUpgradeStepRegistratorClassName()));
	}

	private JSONObject _getModuleJSONObject(UpgradePlan upgradePlan) {
		if (upgradePlan.getError() != null) {
			return JSONUtil.put(
				"bundleSymbolicName", upgradePlan.getBundleSymbolicName()
			).put(
				"error", upgradePlan.getError()
			);
		}

		Object state = _NULL;

		if (upgradePlan.getState() != null) {
			state = _getStateLabel(upgradePlan.getState());
		}

		return JSONUtil.put(
			"buildNumber", _NULL
		).put(
			"buildNumberSteps", _NULL
		).put(
			"bundleSymbolicName", upgradePlan.getBundleSymbolicName()
		).put(
			"edges",
			_getEdgesJSONArray(
				upgradePlan.getUpgradeInfos(),
				upgradePlan.getUpgradeStepRegistratorClassName())
		).put(
			"releaseCreationSteps",
			_getStepsJSONArray(
				upgradePlan.getReleaseCreationSourceStackTraceElements(),
				upgradePlan.getReleaseCreationUpgradeSteps())
		).put(
			"schema", _NULL
		).put(
			"schemaCreation", _NULL
		).put(
			"schemaVersion", _getValue(upgradePlan.getSchemaVersion())
		).put(
			"state", state
		).put(
			"targetSchemaVersion",
			_getValue(upgradePlan.getTargetSchemaVersion())
		).put(
			"updateIndexes", _getValue(upgradePlan.getUpdateIndexes())
		);
	}

	private JSONArray _getModulesJSONArray(
		Set<String> bundleSymbolicNames, boolean full) {

		JSONArray modulesJSONArray = JSONUtil.putAll();

		for (String bundleSymbolicName :
				new TreeSet<>(_upgradeExecutor.getBundleSymbolicNames())) {

			if (!bundleSymbolicNames.isEmpty() &&
				!bundleSymbolicNames.contains(bundleSymbolicName)) {

				continue;
			}

			try {
				modulesJSONArray.put(
					_getModuleJSONObject(bundleSymbolicName, full));
			}
			catch (Throwable throwable) {
				if (_log.isWarnEnabled()) {
					_log.warn(
						"Unable to describe module " + bundleSymbolicName,
						throwable);
				}

				modulesJSONArray.put(
					_getModuleJSONObject(
						new UpgradePlan(bundleSymbolicName, throwable)));
			}
		}

		return modulesJSONArray;
	}

	private List<String> _getRegistratorClassNames(
			Bundle bundle, String serviceComponent)
		throws Exception {

		List<String> registratorClassNames = new ArrayList<>();

		for (URL url : _getServiceComponentURLs(bundle, serviceComponent)) {
			Document document = SAXReaderUtil.read(url);

			for (Element componentElement :
					_getComponentElements(document.getRootElement())) {

				Element implementationElement = componentElement.element(
					"implementation");

				if (implementationElement == null) {
					continue;
				}

				Element serviceElement = componentElement.element("service");

				if (serviceElement == null) {
					continue;
				}

				for (Element provideElement :
						serviceElement.elements("provide")) {

					if (Objects.equals(
							provideElement.attributeValue("interface"),
							UpgradeStepRegistrator.class.getName())) {

						registratorClassNames.add(
							implementationElement.attributeValue("class"));
					}
				}
			}
		}

		Collections.sort(registratorClassNames);

		return registratorClassNames;
	}

	private List<URL> _getServiceComponentURLs(
		Bundle bundle, String serviceComponent) {

		List<URL> urls = new ArrayList<>();

		for (String path : StringUtil.split(serviceComponent)) {
			path = path.trim();

			if (path.startsWith(StringPool.SLASH)) {
				path = path.substring(1);
			}

			int index = path.lastIndexOf(CharPool.SLASH);

			String fileName = path.substring(index + 1);

			if (!fileName.contains(StringPool.STAR)) {
				URL url = bundle.getEntry(path);

				if (url != null) {
					urls.add(url);
				}

				continue;
			}

			String directoryName = StringPool.BLANK;

			if (index >= 0) {
				directoryName = path.substring(0, index + 1);
			}

			Enumeration<String> entryPaths = bundle.getEntryPaths(
				directoryName);

			if (entryPaths == null) {
				continue;
			}

			while (entryPaths.hasMoreElements()) {
				String entryPath = entryPaths.nextElement();

				if (entryPath.endsWith(StringPool.SLASH)) {
					continue;
				}

				if (StringUtil.wildcardMatches(
						entryPath.substring(directoryName.length()), fileName,
						CharPool.QUESTION, CharPool.STAR, CharPool.BACK_SLASH,
						true)) {

					urls.add(bundle.getEntry(entryPath));
				}
			}
		}

		return urls;
	}

	private Object _getStateLabel(int state) {
		if (state == ReleaseConstants.STATE_GOOD) {
			return "good";
		}

		if (state == ReleaseConstants.STATE_IN_PROGRESS) {
			return "inProgress";
		}

		if (state == ReleaseConstants.STATE_UPGRADE_FAILURE) {
			return "upgradeFailure";
		}

		if (state == ReleaseConstants.STATE_VERIFY_FAILURE) {
			return "verifyFailure";
		}

		return _NULL;
	}

	private JSONArray _getStepsJSONArray(
		List<StackTraceElement> sourceStackTraceElements,
		List<UpgradeStep> upgradeSteps) {

		JSONArray jsonArray = JSONUtil.putAll();

		for (int index = 0; index < upgradeSteps.size(); index++) {
			JSONObject jsonObject = JSONUtil.put(
				"className", _getClassName(upgradeSteps.get(index))
			).put(
				"operations", _NULL
			).put(
				"position", index
			).put(
				"sourceClassName", _NULL
			).put(
				"sourceLineNumber", _NULL
			);

			StackTraceElement stackTraceElement = sourceStackTraceElements.get(
				index);

			if (stackTraceElement != null) {
				jsonObject.put(
					"sourceClassName", stackTraceElement.getClassName());

				if (stackTraceElement.getLineNumber() >= 0) {
					jsonObject.put(
						"sourceLineNumber", stackTraceElement.getLineNumber());
				}
			}

			jsonArray.put(jsonObject);
		}

		return jsonArray;
	}

	private JSONArray _getUnsatisfiedRegistratorsJSONArray(
		Set<String> bundleSymbolicNames) {

		Map<String, JSONObject> jsonObjects = new TreeMap<>();

		for (ComponentDescriptionDTO componentDescriptionDTO :
				ReleaseManagerUtil.
					getUpgradeStepRegistratorComponentDescriptionDTOs(
						_serviceComponentRuntime)) {

			BundleDTO bundleDTO = componentDescriptionDTO.bundle;

			if (_isExcluded(bundleDTO.symbolicName, bundleSymbolicNames)) {
				continue;
			}

			for (ComponentConfigurationDTO componentConfigurationDTO :
					_serviceComponentRuntime.getComponentConfigurationDTOs(
						componentDescriptionDTO)) {

				if ((componentConfigurationDTO.state !=
						ComponentConfigurationDTO.FAILED_ACTIVATION) &&
					(componentConfigurationDTO.state !=
						ComponentConfigurationDTO.UNSATISFIED_REFERENCE)) {

					continue;
				}

				JSONArray unsatisfiedReferencesJSONArray = JSONUtil.putAll();

				if (componentConfigurationDTO.unsatisfiedReferences != null) {
					for (UnsatisfiedReferenceDTO unsatisfiedReferenceDTO :
							componentConfigurationDTO.unsatisfiedReferences) {

						unsatisfiedReferencesJSONArray.put(
							JSONUtil.put(
								"name", unsatisfiedReferenceDTO.name
							).put(
								"target",
								_getValue(unsatisfiedReferenceDTO.target)
							));
					}
				}

				jsonObjects.put(
					StringBundler.concat(
						bundleDTO.symbolicName, StringPool.POUND,
						componentDescriptionDTO.implementationClass,
						StringPool.POUND, componentConfigurationDTO.id),
					JSONUtil.put(
						"bundleSymbolicName", bundleDTO.symbolicName
					).put(
						"error", _getValue(componentConfigurationDTO.failure)
					).put(
						"registratorClassName",
						componentDescriptionDTO.implementationClass
					).put(
						"unsatisfiedReferences", unsatisfiedReferencesJSONArray
					));
			}
		}

		return _toJSONArray(jsonObjects.values());
	}

	private JSONArray _getUpgradePlansJSONArray(
		Set<String> bundleSymbolicNames) {

		JSONArray modulesJSONArray = JSONUtil.putAll();

		List<UpgradePlan> upgradePlans = new ArrayList<>(
			_upgradeExecutor.getUpgradePlans());

		upgradePlans.sort(
			Comparator.comparing(UpgradePlan::getBundleSymbolicName));

		for (UpgradePlan upgradePlan : upgradePlans) {
			if (!bundleSymbolicNames.isEmpty() &&
				!bundleSymbolicNames.contains(
					upgradePlan.getBundleSymbolicName())) {

				continue;
			}

			modulesJSONArray.put(_getModuleJSONObject(upgradePlan));
		}

		return modulesJSONArray;
	}

	private Object _getValue(Object value) {
		if (value == null) {
			return _NULL;
		}

		return value;
	}

	private boolean _isExcluded(
		String bundleSymbolicName, Set<String> bundleSymbolicNames) {

		if (!bundleSymbolicNames.isEmpty() &&
			!bundleSymbolicNames.contains(bundleSymbolicName)) {

			return true;
		}

		return false;
	}

	private JSONArray _toJSONArray(Collection<JSONObject> jsonObjects) {
		JSONArray jsonArray = JSONUtil.putAll();

		for (JSONObject jsonObject : jsonObjects) {
			jsonArray.put(jsonObject);
		}

		return jsonArray;
	}

	private static final String _BUNDLE_BLACKLIST_CONFIGURATION_PID =
		"com.liferay.portal.bundle.blacklist.internal.configuration." +
			"BundleBlacklistConfiguration";

	private static final String _COMPONENT_BLACKLIST_CONFIGURATION_PID =
		"com.liferay.portal.component.blacklist.internal.configuration." +
			"ComponentBlacklistConfiguration";

	private static final Object _NULL = org.json.JSONObject.NULL;

	private static final Log _log = LogFactoryUtil.getLog(
		UpgradeDescriber.class);

	private BundleContext _bundleContext;

	@Reference
	private ConfigurationAdmin _configurationAdmin;

	@Reference
	private ReleaseLocalService _releaseLocalService;

	@Reference
	private ServiceComponentRuntime _serviceComponentRuntime;

	@Reference
	private UpgradeExecutor _upgradeExecutor;

}