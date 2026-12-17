/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.akismet.client.test;

import com.liferay.akismet.client.AkismetClient;
import com.liferay.akismet.model.AkismetEntry;
import com.liferay.akismet.service.AkismetEntryLocalService;
import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.osgi.util.ServiceTrackerFactory;
import com.liferay.petra.function.UnsafeSupplier;
import com.liferay.portal.configuration.test.util.ConfigurationTemporarySwapper;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;
import com.liferay.portal.kernel.util.Http;
import com.liferay.portal.kernel.util.ProxyUtil;
import com.liferay.portal.test.log.LogCapture;
import com.liferay.portal.test.log.LogEntry;
import com.liferay.portal.test.log.LoggerTestUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import java.io.IOException;

import java.util.ArrayList;
import java.util.List;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.osgi.framework.FrameworkUtil;
import org.osgi.util.tracker.ServiceTracker;

/**
 * @author Jorge Avalos
 */
@RunWith(Arquillian.class)
public class AkismetClientTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Test
	public void testIsSpam() throws Exception {
		String akismetApiKey = RandomTestUtil.randomString();

		try (ConfigurationTemporarySwapper configurationTemporarySwapper =
				_getConfigurationTemporarySwapper(akismetApiKey)) {

			AkismetClient akismetClient = _getAkismetClient();

			AkismetEntry akismetEntry =
				_akismetEntryLocalService.createAkismetEntry(0);

			List<Http.Options> sentOptions = new ArrayList<>();

			Http http = _swapHttp(akismetClient, sentOptions, () -> "true");

			try {
				Assert.assertTrue(
					akismetClient.isSpam(
						TestPropsValues.getUserId(),
						RandomTestUtil.randomString(), akismetEntry));

				_assertSentOptions(
					sentOptions,
					"https://" + akismetApiKey +
						".rest.akismet.com/1.1/comment-check");

				sentOptions.clear();

				_swapHttp(
					akismetClient, sentOptions,
					() -> {
						throw new IOException();
					});

				try (LogCapture logCapture =
						LoggerTestUtil.configureLog4JLogger(
							"com.liferay.akismet.internal.client." +
								"AkismetClientImpl",
							LoggerTestUtil.ERROR)) {

					Assert.assertFalse(
						akismetClient.isSpam(
							TestPropsValues.getUserId(),
							RandomTestUtil.randomString(), akismetEntry));

					List<LogEntry> logEntries = logCapture.getLogEntries();

					Assert.assertEquals(
						logEntries.toString(), 2, logEntries.size());
				}

				_assertSentOptions(
					sentOptions,
					"https://" + akismetApiKey +
						".rest.akismet.com/1.1/comment-check");
			}
			finally {
				ReflectionTestUtil.setFieldValue(akismetClient, "_http", http);
			}
		}
	}

	@Test
	public void testSubmitHam() throws Exception {
		String akismetApiKey = RandomTestUtil.randomString();

		try (ConfigurationTemporarySwapper configurationTemporarySwapper =
				_getConfigurationTemporarySwapper(akismetApiKey)) {

			AkismetClient akismetClient = _getAkismetClient();

			List<Http.Options> sentOptions = new ArrayList<>();

			Http http = _swapHttp(
				akismetClient, sentOptions, RandomTestUtil::randomString);

			try {
				akismetClient.submitHam(
					TestPropsValues.getCompanyId(),
					RandomTestUtil.randomString(),
					RandomTestUtil.randomString(),
					RandomTestUtil.randomString(),
					RandomTestUtil.randomString(),
					RandomTestUtil.randomString(),
					RandomTestUtil.randomString(),
					RandomTestUtil.randomString(),
					RandomTestUtil.randomString());

				_assertSentOptions(
					sentOptions,
					"https://" + akismetApiKey +
						".rest.akismet.com/1.1/submit-ham");
			}
			finally {
				ReflectionTestUtil.setFieldValue(akismetClient, "_http", http);
			}
		}
	}

	@Test
	public void testSubmitSpam() throws Exception {
		String akismetApiKey = RandomTestUtil.randomString();

		try (ConfigurationTemporarySwapper configurationTemporarySwapper =
				_getConfigurationTemporarySwapper(akismetApiKey)) {

			AkismetClient akismetClient = _getAkismetClient();

			List<Http.Options> sentOptions = new ArrayList<>();

			Http http = _swapHttp(akismetClient, sentOptions, () -> "valid");

			try {
				akismetClient.submitSpam(
					TestPropsValues.getCompanyId(),
					RandomTestUtil.randomString(),
					RandomTestUtil.randomString(),
					RandomTestUtil.randomString(),
					RandomTestUtil.randomString(),
					RandomTestUtil.randomString(),
					RandomTestUtil.randomString(),
					RandomTestUtil.randomString(),
					RandomTestUtil.randomString());

				_assertSentOptions(
					sentOptions,
					"https://" + akismetApiKey +
						".rest.akismet.com/1.1/submit-spam",
					"https://rest.akismet.com/1.1/verify-key");
			}
			finally {
				ReflectionTestUtil.setFieldValue(akismetClient, "_http", http);
			}
		}
	}

	@Test
	public void testVerifyApiKey() throws Exception {
		try (ConfigurationTemporarySwapper configurationTemporarySwapper =
				_getConfigurationTemporarySwapper(
					RandomTestUtil.randomString())) {

			AkismetClient akismetClient = _getAkismetClient();

			List<Http.Options> sentOptions = new ArrayList<>();

			Http http = _swapHttp(akismetClient, sentOptions, () -> "valid");

			try {
				Assert.assertTrue(
					akismetClient.verifyApiKey(
						TestPropsValues.getCompanyId(),
						RandomTestUtil.randomString()));

				_assertSentOptions(
					sentOptions, "https://rest.akismet.com/1.1/verify-key");
			}
			finally {
				ReflectionTestUtil.setFieldValue(akismetClient, "_http", http);
			}
		}
	}

	private void _assertSentOptions(
		List<Http.Options> sentOptions, String... locations) {

		for (int i = 0; i < locations.length; i++) {
			Http.Options options = sentOptions.get(i);

			Assert.assertEquals(locations[i], options.getLocation());
			Assert.assertFalse(options.isFollowRedirects());
		}

		Assert.assertEquals(
			sentOptions.toString(), locations.length, sentOptions.size());
	}

	private AkismetClient _getAkismetClient() throws Exception {
		ServiceTracker<AkismetClient, AkismetClient> serviceTracker =
			ServiceTrackerFactory.open(
				FrameworkUtil.getBundle(AkismetClientTest.class),
				AkismetClient.class);

		try {
			return serviceTracker.waitForService(10_000);
		}
		finally {
			serviceTracker.close();
		}
	}

	private ConfigurationTemporarySwapper _getConfigurationTemporarySwapper(
			String akismetApiKey)
		throws Exception {

		return new ConfigurationTemporarySwapper(
			"com.liferay.akismet.internal.configuration." +
				"AkismetServiceConfiguration",
			HashMapDictionaryBuilder.<String, Object>put(
				"akismetApiKey", akismetApiKey
			).put(
				"messageBoardsEnabled", true
			).build());
	}

	private Http _swapHttp(
		AkismetClient akismetClient, List<Http.Options> sentOptions,
		UnsafeSupplier<String, IOException> unsafeSupplier) {

		return ReflectionTestUtil.getAndSetFieldValue(
			akismetClient, "_http",
			(Http)ProxyUtil.newProxyInstance(
				Http.class.getClassLoader(), new Class<?>[] {Http.class},
				(proxy, method, arguments) -> {
					String methodName = method.getName();

					if (!methodName.equals("URLtoString")) {
						throw new UnsupportedOperationException(methodName);
					}

					sentOptions.add((Http.Options)arguments[0]);

					return unsafeSupplier.get();
				}));
	}

	@Inject
	private AkismetEntryLocalService _akismetEntryLocalService;

}