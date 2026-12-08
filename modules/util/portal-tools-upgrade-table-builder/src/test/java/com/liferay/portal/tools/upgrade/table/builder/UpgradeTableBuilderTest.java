/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.tools.upgrade.table.builder;

import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.test.util.RandomTestUtil;

import java.io.File;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.Assert;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * @author Jorge Avalos
 */
public class UpgradeTableBuilderTest {

	@Test
	public void testBuildUpgradeTable() throws Exception {
		File baseDir = temporaryFolder.newFolder("base");

		Path baseDirPath = baseDir.toPath();

		_write(
			baseDirPath, "service.xml",
			StringBundler.concat(
				"<?xml version=\"1.0\"?>\n<!DOCTYPE service-builder PUBLIC ",
				"\"-//Liferay//DTD Service Builder 7.4.0//EN\" ",
				"\"http://www.liferay.com/dtd/liferay-service-",
				"builder_7_4_0.dtd\">\n\n<service-builder />"));

		String name = RandomTestUtil.randomString();

		Path tablePath = _write(
			baseDirPath, "upgrade/v1_0_0/util/" + name + "Table.java",
			StringBundler.concat(
				"package com.liferay.test.upgrade.v1_0_0.util;\n\npublic ",
				"class ", name, "Table {\n}"));

		File tablesDir = temporaryFolder.newFolder("tables");

		String tableName = RandomTestUtil.randomString();

		String sql = "create table " + tableName + " (id LONG not null)";

		_write(
			tablesDir.toPath(), "1.0.0/" + name + "ModelImpl.java",
			StringBundler.concat(
				"public static final String TABLE_NAME = \"", tableName,
				"\";\npublic static final String TABLE_SQL_CREATE = \"", sql,
				"\";\n"));

		new UpgradeTableBuilder(
			baseDir.getAbsolutePath(), true, null, tablesDir.getAbsolutePath());

		String content = new String(
			Files.readAllBytes(tablePath), StandardCharsets.UTF_8);

		Assert.assertTrue(
			content,
			content.contains("return new BaseDescribableUpgradeProcess("));
		Assert.assertTrue(content, content.contains("\"ifNotExists\", true"));
		Assert.assertTrue(content, content.contains("\"op\", \"createTable\""));
		Assert.assertTrue(
			content, content.contains("\"sql\", _TABLE_SQL_CREATE"));
		Assert.assertTrue(
			content, content.contains("\"tableName\", _TABLE_NAME"));
		Assert.assertTrue(
			content, content.contains("_TABLE_SQL_CREATE = \"" + sql + "\";"));
	}

	@Rule
	public TemporaryFolder temporaryFolder = new TemporaryFolder();

	private Path _write(Path dirPath, String fileName, String content)
		throws Exception {

		Path path = dirPath.resolve(fileName);

		Files.createDirectories(path.getParent());

		Files.write(path, content.getBytes(StandardCharsets.UTF_8));

		return path;
	}

}