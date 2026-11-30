# Upgrade Data Archives

An upgrade data archive is a database dump plus the `data` folder of the bundle that produced it. The upgrade projects under `tests/portal-db-infrastructure` restore an archive, upgrade it to the current portal, and check that the data survived. This folder generates archives through the headless API instead of a Poshi run, so a team adds its data by writing TypeScript against `ApiHelpers`.

## Layout

```
scripts/upgrade-data-archive
├── archives
│   ├── index.ts         # the registry: one entry per archive
│   └── <name>/index.ts  # one archive: feature flags, populate, verify
├── export-database.xml  # runs the legacy repository's export-database target and moves the zip to --out
├── generate.sh          # empties data, starts the bundle, runs run.ts, stops the bundle, exports
├── run.ts               # enables flags, populates and writes the manifest
└── runner               # shared code; an archive never needs to change it
```

## Add an Archive

1. Create `archives/<name>/index.ts` and export an `UpgradeDataArchive` (`runner/upgradeDataArchive.ts`) as its default:

	| Field | Meaning |
	| --- | --- |
	| `name` | The archive name. The zip is `data-archive-<name>-<database type>.zip`. |
	| `featureFlags` | Keys enabled before `populate` through `set-enabled`, which applies a flag before it responds. The run fails when the portal rejects a key, but it does not read the flag back, so exercise each flag in `populate` through a call that fails while the flag is off. |
	| `populate(apiHelpers, manifest)` | Creates the data with `ApiHelpers` and records every entity with `manifest.add(kind, {externalReferenceCode, ...})`. Do not clean up: the data is the archive. |
	| `verify(apiHelpers, manifestData)` | Runs on the upgraded portal and reads every recorded entity back by its external reference code. |

1. Add it to the list in `archives/index.ts`.

1. Add an upgrade project, `tests/portal-db-infrastructure/upgrade-data-archive-<name>`, with a `config.ts` whose `testDir` is `tests/portal-db-infrastructure/upgrade-data-archive` and an `env/set_up.sh` that sets `DATA_ARCHIVE_TYPE="data-archive-<name>"`. Register it in `playwright.config.ts`. The shared spec needs no change: it finds the archive through the manifest the archive carries. Before the upgrade, `set_up.sh` deletes `tools/portal-tools-db-upgrade-client/reports/upgrade_report.txt`, so the row check never reads a report an earlier run wrote.

	When the archive also needs its own spec, such as a check that its pages render in a browser, put it beside the shared spec in `tests/portal-db-infrastructure/upgrade-data-archive` and skip it when the restored archive has no manifest of its type, as `cmsUpgradeDataArchive.spec.ts` does.

`archives/cms` is the reference: it creates a CMS space with a member holding a custom space role, nested folders, folders with custom default permissions and custom permissions, tags and categories, structures that point to other structures (a referenced structure, a repeatable group and related content), basic contents and a basic document with a custom friendly URL, a published entry with a draft, a draft-only entry, and a comment. Comments in a space need the `LPD-43996` feature flag, which the archive declares.

## Generate an Archive

The bundle must point at an empty database, and the portal must be stopped. `generate.sh` deletes `${LIFERAY_HOME}/data`, so the archive holds only the files the new database references.

```bash
export APP_SERVER_TYPE=tomcat
export LIFERAY_HOME=<bundles>
export LIFERAY_PORTAL_URL=http://localhost:8080

scripts/upgrade-data-archive/generate.sh \
	--database-container <container> \
	--database-name lportal \
	--out <dir> \
	--type cms
```

`--database-name` defaults to `lportal` and `--database-type` to `postgresql`. After `run.ts`, `generate.sh` stops the portal and dumps the database with the `export-database` target of the legacy repository, the same step a Poshi upgrade run uses, so `portal.legacy.dir` must point at a checkout of `liferay-qa-portal-legacy-ee`. The zip has the layout `rebuild-legacy-database` reads: `<database type>.sql` at the root plus `data/**`.

## Run the Upgrade Project Against a Local Archive

`rebuild_legacy_database` passes `LEGACY_DATABASE_FILE` to ant as `legacy.database.file`, so a local zip replaces the one in the legacy repository. Use an absolute path, because ant runs from the portal directory:

```bash
export LEGACY_DATABASE_FILE=<dir>/data-archive-cms-postgresql.zip
export PLAYWRIGHT_PROJECT_NAME=portal-db-infrastructure.upgrade-data-archive-cms

tests/portal-db-infrastructure/upgrade-data-archive-cms/env/set_up.sh

yarn test --project=portal-db-infrastructure.upgrade-data-archive-cms
```

`set_up.sh` fails on any `ERROR` or `FATAL` line in the upgrade log. The spec then fails when a table has fewer rows after the upgrade than before, as the upgrade report records them, unless the table is in `ROW_LOSS_ALLOWED_TABLE_NAMES`, and it runs the archive's `verify`. A table that an upgrade step drops counts as a loss too, so a table that is dropped on purpose belongs in that list. When the archive is already at the current schema, the upgrade runs no upgrade processes and writes no report, and the row check is skipped.

## Manifest Compatibility

An archive is generated once, on the release it represents, and verified by every later master. The manifest is what lets an old archive and a new `verify` agree. It is written to `data/upgrade-data-archive/<name>.json`, so it travels inside the zip and restores with the data.

```json
{
	"entities": {
		"space": [
			{
				"externalReferenceCode": "UPGRADE_DATA_ARCHIVE_CMS_SPACE",
				"name": "Upgrade Data Archive CMS"
			}
		]
	},
	"formatVersion": 1,
	"generatedAt": "2026-11-13T00:00:00.000Z",
	"portalBuildNumber": 7413,
	"type": "cms"
}
```

1. **Fields are only added.** A field is never removed or renamed. A rename is a new field, and the old one stays readable.

1. **Every field added after the first version is optional in `verify`.** An archive generated before the field existed does not have it.

1. **`verify` ignores what it does not know**: unknown entity kinds and unknown fields. An unknown archive `type` is different: it fails the test, because an archive whose `verify` was removed would otherwise pass while checking nothing.

1. **`externalReferenceCode` is required on every entity**, since it is how `verify` finds the entity after the upgrade. `manifest.add` refuses an entity without one.

1. **`formatVersion` changes only on a breaking change** to the shape above. `readManifests` refuses a version newer than it knows, and master keeps a reader for every version still present in a stored archive.