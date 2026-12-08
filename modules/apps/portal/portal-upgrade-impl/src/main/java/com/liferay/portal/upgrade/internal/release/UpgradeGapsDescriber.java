/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.upgrade.internal.release;

import com.liferay.petra.function.UnsafeSupplier;
import com.liferay.petra.string.CharPool;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.ArrayUtil;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.kernel.xml.Document;
import com.liferay.portal.kernel.xml.Element;
import com.liferay.portal.kernel.xml.SAXReaderUtil;
import com.liferay.portal.upgrade.internal.release.util.ReleaseManagerUtil;
import com.liferay.portal.upgrade.registry.UpgradeStepRegistrator;

import java.net.URL;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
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
import org.osgi.service.component.ComponentConstants;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.runtime.ServiceComponentRuntime;
import org.osgi.service.component.runtime.dto.ComponentConfigurationDTO;
import org.osgi.service.component.runtime.dto.ComponentDescriptionDTO;
import org.osgi.service.component.runtime.dto.UnsatisfiedReferenceDTO;

/**
 * @author Jorge Avalos
 */
@Component(service = UpgradeGapsDescriber.class)
public class UpgradeGapsDescriber {

	public JSONObject describe(Set<String> bundleSymbolicNames) {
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

	@Activate
	protected void activate(BundleContext bundleContext) {
		_bundleContext = bundleContext;
	}

	private JSONArray _getBlacklistedBundlesJSONArray(
			Set<String> bundleSymbolicNames)
		throws Exception {

		JSONArray jsonArray = JSONUtil.putAll();

		for (String blacklistBundleSymbolicName :
				_getConfigurationValues(
					"blacklistBundleSymbolicNames",
					_BUNDLE_BLACKLIST_CONFIGURATION_PID)) {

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

			if (_isExcluded(bundleDTO.symbolicName, bundleSymbolicNames) ||
				!blacklistComponentNames.contains(
					componentDescriptionDTO.name) ||
				_serviceComponentRuntime.isComponentEnabled(
					componentDescriptionDTO)) {

				continue;
			}

			jsonObjects.put(
				StringBundler.concat(
					bundleDTO.symbolicName, StringPool.POUND,
					componentDescriptionDTO.implementationClass,
					StringPool.POUND, componentDescriptionDTO.name,
					StringPool.POUND, bundleDTO.id),
				JSONUtil.put(
					"bundleSymbolicName", bundleDTO.symbolicName
				).put(
					"configurationPid", _COMPONENT_BLACKLIST_CONFIGURATION_PID
				).put(
					"registratorClassName",
					componentDescriptionDTO.implementationClass
				));
		}

		return _toJSONArray(jsonObjects);
	}

	private String _getBundleStateLabel(int state) {
		if (state == Bundle.INSTALLED) {
			return "INSTALLED";
		}

		if (state == Bundle.RESOLVED) {
			return "RESOLVED";
		}

		if (state == Bundle.STOPPING) {
			return "STOPPING";
		}

		return String.valueOf(state);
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

		Set<String> values = new TreeSet<>();

		Configuration[] configurations = _configurationAdmin.listConfigurations(
			StringBundler.concat(
				StringPool.OPEN_PARENTHESIS, Constants.SERVICE_PID,
				StringPool.EQUAL, pid, StringPool.CLOSE_PARENTHESIS));

		if (ArrayUtil.isEmpty(configurations)) {
			return values;
		}

		Configuration configuration = configurations[0];

		Dictionary<String, Object> properties = configuration.getProperties();

		if (properties == null) {
			return values;
		}

		Object value = properties.get(key);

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

	private JSONObject _getInactiveBundleJSONObject(
		Bundle bundle, String serviceComponent, int state) {

		JSONObject jsonObject = JSONUtil.put(
			"bundleSymbolicName", bundle.getSymbolicName()
		).put(
			"state", _getBundleStateLabel(state)
		);

		try {
			List<String> registratorClassNames = _getRegistratorClassNames(
				bundle, serviceComponent);

			if (registratorClassNames.isEmpty()) {
				return null;
			}

			return jsonObject.put(
				"registratorClassNames",
				JSONFactoryUtil.createJSONArray(registratorClassNames));
		}
		catch (Exception exception) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Unable to read the components of bundle " +
						bundle.getSymbolicName(),
					exception);
			}

			return jsonObject.put(
				"error", exception.toString()
			).put(
				"registratorClassNames", _NULL
			);
		}
	}

	private JSONArray _getInactiveBundlesJSONArray(
		Set<String> bundleSymbolicNames) {

		Map<String, JSONObject> jsonObjects = new TreeMap<>();

		for (Bundle bundle : _bundleContext.getBundles()) {
			int state = bundle.getState();

			if ((state == Bundle.ACTIVE) || (state == Bundle.STARTING) ||
				_isExcluded(bundle.getSymbolicName(), bundleSymbolicNames)) {

				continue;
			}

			Dictionary<String, String> headers = bundle.getHeaders(
				StringPool.BLANK);

			String serviceComponent = headers.get(
				ComponentConstants.SERVICE_COMPONENT);

			if ((headers.get(Constants.FRAGMENT_HOST) != null) ||
				Validator.isNull(serviceComponent)) {

				continue;
			}

			JSONObject jsonObject = _getInactiveBundleJSONObject(
				bundle, serviceComponent, state);

			if (jsonObject == null) {
				continue;
			}

			jsonObjects.put(
				bundle.getSymbolicName() + StringPool.POUND +
					bundle.getBundleId(),
				jsonObject);
		}

		return _toJSONArray(jsonObjects);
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
				Element serviceElement = componentElement.element("service");

				if ((implementationElement == null) ||
					(serviceElement == null)) {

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

			String directoryName = path.substring(0, index + 1);

			Enumeration<String> entryPaths = bundle.getEntryPaths(
				directoryName);

			if (entryPaths == null) {
				continue;
			}

			while (entryPaths.hasMoreElements()) {
				String entryPath = entryPaths.nextElement();

				if (!entryPath.endsWith(StringPool.SLASH) &&
					StringUtil.wildcardMatches(
						entryPath.substring(directoryName.length()), fileName,
						CharPool.QUESTION, CharPool.STAR, CharPool.BACK_SLASH,
						true)) {

					urls.add(bundle.getEntry(entryPath));
				}
			}
		}

		return urls;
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
						"unsatisfiedReferences",
						_getUnsatisfiedReferencesJSONArray(
							componentConfigurationDTO.unsatisfiedReferences)
					));
			}
		}

		return _toJSONArray(jsonObjects);
	}

	private JSONArray _getUnsatisfiedReferencesJSONArray(
		UnsatisfiedReferenceDTO[] unsatisfiedReferenceDTOs) {

		JSONArray jsonArray = JSONUtil.putAll();

		if (unsatisfiedReferenceDTOs == null) {
			return jsonArray;
		}

		for (UnsatisfiedReferenceDTO unsatisfiedReferenceDTO :
				unsatisfiedReferenceDTOs) {

			jsonArray.put(
				JSONUtil.put(
					"name", unsatisfiedReferenceDTO.name
				).put(
					"target", _getValue(unsatisfiedReferenceDTO.target)
				));
		}

		return jsonArray;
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

	private JSONArray _toJSONArray(Map<String, JSONObject> jsonObjects) {
		Collection<JSONObject> values = jsonObjects.values();

		return JSONUtil.putAll(values.toArray());
	}

	private static final String _BUNDLE_BLACKLIST_CONFIGURATION_PID =
		"com.liferay.portal.bundle.blacklist.internal.configuration." +
			"BundleBlacklistConfiguration";

	private static final String _COMPONENT_BLACKLIST_CONFIGURATION_PID =
		"com.liferay.portal.component.blacklist.internal.configuration." +
			"ComponentBlacklistConfiguration";

	private static final Object _NULL = org.json.JSONObject.NULL;

	private static final Log _log = LogFactoryUtil.getLog(
		UpgradeGapsDescriber.class);

	private BundleContext _bundleContext;

	@Reference
	private ConfigurationAdmin _configurationAdmin;

	@Reference
	private ServiceComponentRuntime _serviceComponentRuntime;

}