/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.upgrade.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.dao.jdbc.DataAccess;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.model.Release;
import com.liferay.portal.kernel.model.ReleaseConstants;
import com.liferay.portal.kernel.service.ReleaseLocalService;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.util.PropsValuesTestUtil;
import com.liferay.portal.kernel.upgrade.DummyUpgradeStep;
import com.liferay.portal.kernel.upgrade.util.UpgradeProcessUtil;
import com.liferay.portal.test.log.LogCapture;
import com.liferay.portal.test.log.LoggerTestUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.upgrade.registry.UpgradeStepRegistrator;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.After;
import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.FrameworkUtil;
import org.osgi.framework.ServiceReference;
import org.osgi.framework.ServiceRegistration;

/**
 * @author István András Dézsi
 */
@RunWith(Arquillian.class)
public class UpgradeExecutorTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@After
	public void tearDown() {
		if (_serviceRegistration != null) {
			_serviceRegistration.unregister();
		}
	}

	@Test
	public void testExecuteUpgradeInfosWithInterruptedUpgrade()
		throws Exception {

		Bundle bundle = FrameworkUtil.getBundle(UpgradeExecutorTest.class);

		String bundleSymbolicName = bundle.getSymbolicName();

		_testExecuteUpgradeInfos(
			bundle, ReleaseConstants.STATE_IN_PROGRESS,
			StringBundler.concat(
				"Resuming the upgrade of ", bundleSymbolicName,
				" from schema version 1.0.0 after an interruption"));
	}

	@Test
	public void testExecuteUpgradeInfosWithoutInterruptedUpgrade()
		throws Exception {

		_testExecuteUpgradeInfos(
			FrameworkUtil.getBundle(UpgradeExecutorTest.class),
			ReleaseConstants.STATE_GOOD);
	}

	@Test
	public void testExecuteWithFailedRegistration() throws Exception {
		Bundle bundle = FrameworkUtil.getBundle(UpgradeExecutorTest.class);

		String bundleSymbolicName = bundle.getSymbolicName();

		_registerUpgradeStepRegistrator(bundle);

		try {
			Set<String> bundleSymbolicNames = ReflectionTestUtil.invoke(
				_upgradeExecutor, "getBundleSymbolicNames", new Class<?>[0]);

			Assert.assertTrue(
				bundleSymbolicNames.toString(),
				bundleSymbolicNames.contains(bundleSymbolicName));

			Set<String> failedBundleSymbolicNames = ReflectionTestUtil.invoke(
				_upgradeExecutor, "getFailedBundleSymbolicNames",
				new Class<?>[0]);

			Assert.assertTrue(
				failedBundleSymbolicNames.toString(),
				failedBundleSymbolicNames.contains(bundleSymbolicName));

			ReflectionTestUtil.invoke(
				_upgradeExecutor, "execute",
				new Class<?>[] {Bundle.class, List.class}, bundle,
				_getUpgradeInfos(bundleSymbolicName));

			failedBundleSymbolicNames = ReflectionTestUtil.invoke(
				_upgradeExecutor, "getFailedBundleSymbolicNames",
				new Class<?>[0]);

			Assert.assertFalse(
				failedBundleSymbolicNames.toString(),
				failedBundleSymbolicNames.contains(bundleSymbolicName));
		}
		finally {
			Release release = _releaseLocalService.fetchRelease(
				bundleSymbolicName);

			if (release != null) {
				_releaseLocalService.deleteRelease(release);
			}
		}
	}

	@Test
	public void testGetUpgradeInfosWithFailedRegistration() {
		Bundle bundle = FrameworkUtil.getBundle(UpgradeExecutorTest.class);

		String bundleSymbolicName = bundle.getSymbolicName();

		AtomicInteger registerCount = _registerUpgradeStepRegistrator(bundle);

		List<?> upgradeInfos = _getUpgradeInfos(bundleSymbolicName);

		Assert.assertEquals(2, registerCount.get());
		Assert.assertEquals(upgradeInfos.toString(), 1, upgradeInfos.size());

		Set<String> failedBundleSymbolicNames = ReflectionTestUtil.invoke(
			_upgradeExecutor, "getFailedBundleSymbolicNames", new Class<?>[0]);

		Assert.assertTrue(
			failedBundleSymbolicNames.toString(),
			failedBundleSymbolicNames.contains(bundleSymbolicName));

		_serviceRegistration.unregister();

		_serviceRegistration = null;

		failedBundleSymbolicNames = ReflectionTestUtil.invoke(
			_upgradeExecutor, "getFailedBundleSymbolicNames", new Class<?>[0]);

		Assert.assertFalse(
			failedBundleSymbolicNames.toString(),
			failedBundleSymbolicNames.contains(bundleSymbolicName));

		Release release = _releaseLocalService.addRelease(
			bundleSymbolicName, "1.0.0");

		Class<?> clazz = _upgradeExecutor.getClass();

		try (SafeCloseable safeCloseable =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"UPGRADE_DATABASE_AUTO_RUN", false, false);
			LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				clazz.getName(), LoggerTestUtil.OFF)) {

			_registerUpgradeStepRegistrator(bundle);

			try {
				_getUpgradeInfos(bundleSymbolicName);

				Assert.fail();
			}
			catch (IllegalStateException illegalStateException) {
			}

			failedBundleSymbolicNames = ReflectionTestUtil.invoke(
				_upgradeExecutor, "getFailedBundleSymbolicNames",
				new Class<?>[0]);

			Assert.assertTrue(
				failedBundleSymbolicNames.toString(),
				failedBundleSymbolicNames.contains(bundleSymbolicName));
		}
		finally {
			_releaseLocalService.deleteRelease(release);
		}
	}

	@Test
	public void testGetUpgradePlans() throws Exception {
		Bundle bundle = FrameworkUtil.getBundle(UpgradeExecutorTest.class);

		String bundleSymbolicName = bundle.getSymbolicName();

		_releaseLocalService.addRelease(bundleSymbolicName, "1.0.0");

		List<String> upgradeStepNames = new CopyOnWriteArrayList<>();

		try {
			UpgradeProcessUtil.setDescribe(true);

			_registerUpgradeStepRegistrator(bundle, upgradeStepNames);

			BundleContext bundleContext = bundle.getBundleContext();

			Collection<ServiceReference<Release>> serviceReferences =
				bundleContext.getServiceReferences(
					Release.class,
					StringBundler.concat(
						"(&(release.bundle.symbolic.name=", bundleSymbolicName,
						")(release.schema.version=3.0.0))"));

			Assert.assertEquals(
				serviceReferences.toString(), 1, serviceReferences.size());

			JSONObject moduleJSONObject = _getModuleJSONObject(
				bundleSymbolicName);

			_assertEdges(
				moduleJSONObject, "1.0.0", "2.0.0", "2.0.0", "3.0.0");

			Assert.assertEquals(
				"1.0.0", moduleJSONObject.getString("schemaVersion"));
			Assert.assertEquals(
				"3.0.0", moduleJSONObject.getString("targetSchemaVersion"));

			Assert.assertEquals(
				upgradeStepNames.toString(), 0, upgradeStepNames.size());

			_assertReleaseRow(bundleSymbolicName, "1.0.0");

			Release release = _releaseLocalService.fetchRelease(
				bundleSymbolicName);

			Assert.assertEquals("1.0.0", release.getSchemaVersion());

			_serviceRegistration.unregister();

			_registerUpgradeStepRegistrator(bundle, upgradeStepNames);

			JSONObject restartedModuleJSONObject = _getModuleJSONObject(
				bundleSymbolicName);

			Assert.assertEquals(
				moduleJSONObject.toString(),
				restartedModuleJSONObject.toString());

			UpgradeProcessUtil.setDescribe(false);

			ReflectionTestUtil.invoke(
				_upgradeExecutor, "execute",
				new Class<?>[] {Bundle.class, List.class}, bundle,
				_getUpgradeInfos(bundleSymbolicName));

			Assert.assertEquals(
				Arrays.asList("1.0.0-2.0.0", "2.0.0-3.0.0"), upgradeStepNames);

			_assertReleaseRow(bundleSymbolicName, "3.0.0");
		}
		finally {
			_tearDownUpgradePlan(bundleSymbolicName);
		}
	}

	@Test
	public void testGetUpgradePlansWithFailedRegistration() throws Exception {
		Bundle bundle = FrameworkUtil.getBundle(UpgradeExecutorTest.class);

		String bundleSymbolicName = bundle.getSymbolicName();

		AtomicInteger registerCount = new AtomicInteger();

		BundleContext bundleContext = bundle.getBundleContext();

		Class<?> clazz = _upgradeExecutor.getClass();

		try (LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				clazz.getName(), LoggerTestUtil.OFF)) {

			UpgradeProcessUtil.setDescribe(true);

			UpgradeStepRegistrator upgradeStepRegistrator =
				upgradeStepRegistry -> {
					upgradeStepRegistry.register(
						"0.0.0", "1.0.0", new DummyUpgradeStep());

					if (registerCount.incrementAndGet() == 1) {
						throw new IllegalStateException();
					}
				};

			_serviceRegistration = bundleContext.registerService(
				UpgradeStepRegistrator.class, upgradeStepRegistrator, null);

			JSONObject moduleJSONObject = _getModuleJSONObject(
				bundleSymbolicName);

			Assert.assertEquals(
				IllegalStateException.class.getName(),
				moduleJSONObject.getString("error"));

			Set<String> failedBundleSymbolicNames = ReflectionTestUtil.invoke(
				_upgradeExecutor, "getFailedBundleSymbolicNames",
				new Class<?>[0]);

			Assert.assertTrue(
				failedBundleSymbolicNames.toString(),
				failedBundleSymbolicNames.contains(bundleSymbolicName));

			_serviceRegistration.unregister();

			_serviceRegistration = bundleContext.registerService(
				UpgradeStepRegistrator.class, upgradeStepRegistrator, null);

			moduleJSONObject = _getModuleJSONObject(bundleSymbolicName);

			Assert.assertFalse(moduleJSONObject.has("error"));

			_assertEdges(moduleJSONObject, "0.0.0", "1.0.0");

			Assert.assertFalse(
				failedBundleSymbolicNames.toString(),
				failedBundleSymbolicNames.contains(bundleSymbolicName));
		}
		finally {
			_tearDownUpgradePlan(bundleSymbolicName);
		}
	}

	@Test
	public void testGetUpgradePlansWithUnsavedRelease() throws Exception {
		Bundle bundle = FrameworkUtil.getBundle(UpgradeExecutorTest.class);

		String bundleSymbolicName = bundle.getSymbolicName();

		List<String> upgradeStepNames = new CopyOnWriteArrayList<>();

		try {
			UpgradeProcessUtil.setDescribe(true);

			ReflectionTestUtil.invoke(
				_releasePublisher, "publishUnsavedRelease",
				new Class<?>[] {String.class, boolean.class, String.class},
				bundleSymbolicName, true, "2.0.0");

			_registerUpgradeStepRegistrator(bundle, upgradeStepNames);

			JSONObject moduleJSONObject = _getModuleJSONObject(
				bundleSymbolicName);

			_assertEdges(moduleJSONObject, "2.0.0", "3.0.0");

			Assert.assertEquals(
				"2.0.0", moduleJSONObject.getString("schemaVersion"));

			Assert.assertNull(
				_releaseLocalService.fetchRelease(bundleSymbolicName));
		}
		finally {
			_tearDownUpgradePlan(bundleSymbolicName);
		}
	}

	private void _assertEdges(
		JSONObject moduleJSONObject, String... schemaVersions) {

		JSONArray edgesJSONArray = moduleJSONObject.getJSONArray("edges");

		Assert.assertEquals(
			edgesJSONArray.toString(), schemaVersions.length / 2,
			edgesJSONArray.length());

		for (int i = 0; i < edgesJSONArray.length(); i++) {
			JSONObject edgeJSONObject = edgesJSONArray.getJSONObject(i);

			Assert.assertEquals(
				schemaVersions[i * 2],
				edgeJSONObject.getString("fromSchemaVersion"));
			Assert.assertEquals(
				schemaVersions[(i * 2) + 1],
				edgeJSONObject.getString("toSchemaVersion"));
		}
	}

	private void _assertReleaseRow(
			String bundleSymbolicName, String schemaVersion)
		throws Exception {

		try (Connection connection = DataAccess.getConnection();
			PreparedStatement preparedStatement = connection.prepareStatement(
				"select schemaVersion, state_ from Release_ where " +
					"servletContextName = ?")) {

			preparedStatement.setString(1, bundleSymbolicName);

			try (ResultSet resultSet = preparedStatement.executeQuery()) {
				Assert.assertTrue(resultSet.next());
				Assert.assertEquals(
					schemaVersion, resultSet.getString("schemaVersion"));
				Assert.assertEquals(
					ReleaseConstants.STATE_GOOD, resultSet.getInt("state_"));
			}
		}
	}

	private JSONObject _getModuleJSONObject(String bundleSymbolicName) {
		JSONObject jsonObject = ReflectionTestUtil.invoke(
			_upgradeDescriber, "describeUpgradePlans",
			new Class<?>[] {Set.class},
			Collections.singleton(bundleSymbolicName));

		JSONArray modulesJSONArray = jsonObject.getJSONArray("modules");

		Assert.assertEquals(
			modulesJSONArray.toString(), 1, modulesJSONArray.length());

		return modulesJSONArray.getJSONObject(0);
	}

	private List<?> _getUpgradeInfos(String bundleSymbolicName) {
		return ReflectionTestUtil.invoke(
			_upgradeExecutor, "getUpgradeInfos", new Class<?>[] {String.class},
			bundleSymbolicName);
	}

	private AtomicInteger _registerUpgradeStepRegistrator(Bundle bundle) {
		AtomicInteger registerCount = new AtomicInteger();

		BundleContext bundleContext = bundle.getBundleContext();

		Class<?> clazz = _upgradeExecutor.getClass();

		try (LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				clazz.getName(), LoggerTestUtil.OFF)) {

			_serviceRegistration = bundleContext.registerService(
				UpgradeStepRegistrator.class,
				upgradeStepRegistry -> {
					upgradeStepRegistry.register(
						"0.0.0", "1.0.0", new DummyUpgradeStep());

					if (registerCount.incrementAndGet() == 1) {
						throw new IllegalStateException();
					}
				},
				null);
		}

		return registerCount;
	}

	private void _registerUpgradeStepRegistrator(
		Bundle bundle, List<String> upgradeStepNames) {

		BundleContext bundleContext = bundle.getBundleContext();

		_serviceRegistration = bundleContext.registerService(
			UpgradeStepRegistrator.class,
			upgradeStepRegistry -> {
				upgradeStepRegistry.register(
					"1.0.0", "2.0.0",
					() -> upgradeStepNames.add("1.0.0-2.0.0"));
				upgradeStepRegistry.register(
					"2.0.0", "3.0.0",
					() -> upgradeStepNames.add("2.0.0-3.0.0"));
			},
			null);
	}

	private void _tearDownUpgradePlan(String bundleSymbolicName) {
		UpgradeProcessUtil.setDescribe(false);

		if (_serviceRegistration != null) {
			_serviceRegistration.unregister();

			_serviceRegistration = null;
		}

		Map<String, ?> upgradePlans = ReflectionTestUtil.getFieldValue(
			_upgradeExecutor, "_upgradePlans");

		upgradePlans.remove(bundleSymbolicName);

		Release unsavedRelease = ReflectionTestUtil.invoke(
			_releasePublisher, "fetchUnsavedRelease",
			new Class<?>[] {String.class}, bundleSymbolicName);

		if (unsavedRelease != null) {
			ReflectionTestUtil.invoke(
				_releasePublisher, "unpublish", new Class<?>[] {Release.class},
				unsavedRelease);
		}

		Release release = _releaseLocalService.fetchRelease(
			bundleSymbolicName);

		if (release != null) {
			_releaseLocalService.deleteRelease(release);
		}
	}

	private void _testExecuteUpgradeInfos(
			Bundle bundle, int state, String... expectedMessages)
		throws Exception {

		String bundleSymbolicName = bundle.getSymbolicName();

		Release release = _releaseLocalService.addRelease(
			bundleSymbolicName, "1.0.0");

		release.setState(state);

		release = _releaseLocalService.updateRelease(release);

		try {
			BundleContext bundleContext = bundle.getBundleContext();

			try (SafeCloseable safeCloseable =
					PropsValuesTestUtil.swapWithSafeCloseable(
						"UPGRADE_DATABASE_AUTO_RUN", false, false)) {

				_serviceRegistration = bundleContext.registerService(
					UpgradeStepRegistrator.class,
					upgradeStepRegistry -> upgradeStepRegistry.register(
						"1.0.0", "2.0.0", new DummyUpgradeStep()),
					null);
			}

			Class<?> clazz = _upgradeExecutor.getClass();

			try (LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
					clazz.getName(), LoggerTestUtil.WARN)) {

				ReflectionTestUtil.invoke(
					_upgradeExecutor, "executeUpgradeInfos",
					new Class<?>[] {Bundle.class, List.class}, bundle,
					_getUpgradeInfos(bundleSymbolicName));

				Assert.assertEquals(
					Arrays.asList(expectedMessages), logCapture.getMessages());
			}

			Release persistedRelease = _releaseLocalService.fetchRelease(
				bundleSymbolicName);

			Assert.assertEquals("2.0.0", persistedRelease.getSchemaVersion());
			Assert.assertEquals(
				ReleaseConstants.STATE_GOOD, persistedRelease.getState());
		}
		finally {
			release = _releaseLocalService.fetchRelease(bundleSymbolicName);

			if (release != null) {
				_releaseLocalService.deleteRelease(release);
			}
		}
	}

	@Inject
	private ReleaseLocalService _releaseLocalService;

	@Inject(
		filter = "component.name=com.liferay.portal.upgrade.internal.release.ReleasePublisher",
		type = Inject.NoType.class
	)
	private Object _releasePublisher;

	private ServiceRegistration<UpgradeStepRegistrator> _serviceRegistration;

	@Inject(
		filter = "component.name=com.liferay.portal.upgrade.internal.release.UpgradeDescriber",
		type = Inject.NoType.class
	)
	private Object _upgradeDescriber;

	@Inject(
		filter = "component.name=com.liferay.portal.upgrade.internal.executor.UpgradeExecutor",
		type = Inject.NoType.class
	)
	private Object _upgradeExecutor;

}