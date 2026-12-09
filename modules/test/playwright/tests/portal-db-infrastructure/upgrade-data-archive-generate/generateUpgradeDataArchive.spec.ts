/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {expect, test} from '@playwright/test';
import {readdirSync} from 'fs';
import path from 'path';

import {
	MANIFEST_FORMAT_VERSION,
	ManifestData,
} from '../../../scripts/upgrade-data-archive/runner/manifest';
import {getZipEntryNames, readFileFromZip} from '../../../utils/zip';

test(
	'Generates an upgrade data archive with the database dump and the manifest',
	{tag: '@LPD-113900'},
	async () => {
		const upgradeDataArchiveDir = path.resolve(
			__dirname,
			'../../../../../../build/upgrade-data-archive'
		);

		const upgradeDataArchiveFileNames = readdirSync(upgradeDataArchiveDir, {
			encoding: 'utf8',
			recursive: true,
		}).filter((fileName) =>
			/data-archive-.+-postgresql\.zip$/.test(fileName)
		);

		expect(upgradeDataArchiveFileNames).toHaveLength(1);

		const upgradeDataArchiveFile = path.join(
			upgradeDataArchiveDir,
			upgradeDataArchiveFileNames[0]
		);

		const upgradeDataArchiveFileName = path.basename(
			upgradeDataArchiveFile
		);

		const name = upgradeDataArchiveFileName.replace(
			/^data-archive-(.+)-postgresql\.zip$/,
			'$1'
		);

		const entryNames = await getZipEntryNames(upgradeDataArchiveFile);

		expect(entryNames).toContain('postgresql.sql');

		const manifestFileName = `data/upgrade-data-archive/${name}.json`;

		expect(entryNames).toContain(manifestFileName);

		const manifest: ManifestData = JSON.parse(
			await readFileFromZip(manifestFileName, upgradeDataArchiveFile)
		);

		expect(manifest.formatVersion).toBe(MANIFEST_FORMAT_VERSION);

		const externalReferenceCodes = Object.values(manifest.entities)
			.flat()
			.map((entity) => entity.externalReferenceCode);

		expect(externalReferenceCodes).not.toHaveLength(0);

		const sql = await readFileFromZip(
			'postgresql.sql',
			upgradeDataArchiveFile
		);

		const dumpedFieldValues = new Set(sql.split(/[\t\n]/));

		const missingExternalReferenceCodes = externalReferenceCodes.filter(
			(externalReferenceCode) =>
				!dumpedFieldValues.has(externalReferenceCode)
		);

		expect(missingExternalReferenceCodes).toEqual([]);
	}
);
