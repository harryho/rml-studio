# Repository restructure — design

- **Status:** accepted and implemented on `refactor/repository-structure`
  (rollout commits 1–2 = `054956f`, `7f469f3`; the docs commit closes it). Both
  "open for review" calls were resolved as written. Sequencing deviation: the
  branch was cut from `fix/pre-publish-hygiene` (`1a4a53b`) rather than from a
  merged `main`; history is linear, so `main` absorbs everything by
  fast-forward at merge time.
- **Date:** 2026-11-21
- **Branch:** `refactor/repository-structure` (cut from
  `fix/pre-publish-hygiene` @ `1a4a53b`; `main` fast-forwards at merge)
- **Scope:** file and directory layout only. No package reorganisation, no behaviour
  change beyond the path resolution listed below.

## Summary

The application module sits at `src/rmls`, so the source tree reads
`src/rmls/src/main/java/…` and `src` means two different things depending on depth.
Runtime assets (themes, `log4j.properties`, demo data, test fixtures), vendored
binaries and build output share the module root, so the working tree is cluttered
even though git ignores most of it.

This design moves the Maven module to the repository root and splits the non-code
files by lifecycle: source, UI resources, runtime configuration, demo data, test
fixtures, vendored binaries, packaging inputs, scripts, and generated output.

## Problem

Evidence from the current tree:

| Symptom | Detail |
|---|---|
| Double `src` | `src/rmls/src/main/java/com/rm/app/...` — the first `src` is a container, the second is Maven's. Every path in docs and scripts carries the prefix. |
| Assets and output mixed | `src/rmls/` holds `pom.xml` next to `target/`, `dist-win/`, `rmls-1.0.0-win.jar`, `cache/`, `logs/`, four `.theme` files, `log4j.properties`, `app.ico`, `Test/`, `data/`, `thirdparty/` and three scripts. |
| Dead weight | `data/myd/` (448 KB, exact duplicate datasets, referenced only by the README), `2/3/4.theme` (unreferenced), `app.ico` (never passed to jpackage), `data/my/*.xml` (era XML exports, referenced by nothing). |
| Fixtures resolved through the working directory | `RmlsProbeIT` opens `"Test/Audit.rmls"` as a filesystem path, so the probe only runs from the module root. |
| Theme loading depends on the launcher | TinyLaF searches `/Default.theme` on the classpath root and in the working directory. The theme is neither a resource nor resolved from the application root. |

## Goals

1. `src/` means exactly one thing: the two primary source roots, `main` and `test`.
   Third-party source lives outside it, in `thirdparty/src/java`.
2. Every non-code file lives where its lifecycle says it should: shipped resource,
   user-editable configuration, demo content, test fixture, vendored binary,
   packaging input, or build output.
3. The working tree seen by a new contributor (`tree -L 3`) shows only tracked
   content plus ignored, conventional build directories.
4. The 49-row probe suite and the packaged app keep working; the app image keeps
   the single-root layout that the previous work established.

## Non-goals

- Repackaging `com.rm.app` (UI-in-domain, static context, duplication, R string
  building) — tracked separately in the review backlog.
- Multi-module builds, JPMS modules, or a Gradle migration.
- Changing the flow file format, its class-name keys, or the `com.rm.*` package names.
- Producing a single-file installer (`jpackage --type exe`).
- Version bump.

## Decisions

**D1 — Module at the repository root.** `/pom.xml` and `/src/main/java`. A single-app
repo does not need a nesting level to distinguish modules; `src/` regains its
standard Maven meaning and holds exactly two roots, `main` and `test`. Rejected:
`app/` (still yields `app/src/main`, adds a level without a second module to justify
it); `src/rmls` → `rmls/` (keeps the asset clutter).

**D2 — Split assets by lifecycle.**

| Lifecycle | Location |
|---|---|
| Ships inside the jar | `src/main/resources/` (existing `com/rm/…` + new `themes/`) |
| Shipped, user-editable | `config/log4j.properties` |
| Demo content shipped beside the app | `demo/flows/`, `demo/data/` |
| Test-only fixtures | `src/test/resources/flows/` |
| Vendored binaries and their sources | `thirdparty/` (`*.jar`, `src/java`) |
| Packaging inputs | `packaging/` |
| Dev/build entry points | `scripts/` |
| Generated | `target/`, `dist/`, `.m2/`, `cache/`, `logs/`, `rmflow/` |

**D3 — Themes become classpath resources, loaded explicitly.** The four theme files
move to `src/main/resources/themes/`. `RMApp` loads `themes/Default.theme` through
`Theme.loadTheme(URL, int)` before `setLookAndFeel`, mirroring the style-id loop in
`tools/MakeTheme.java` (`TINY_STYLE`, `YQ_STYLE`, `CUSTOM_STYLE`, `W99_STYLE`).
This is required, not cosmetic: TinyLaF only auto-discovers `/Default.theme` at the
classpath root or in the working directory, so a `themes/` subfolder is invisible to
its built-in search. Loading explicitly also removes the launcher-CWD dependency.

**D4 — Logging configuration stays external** at `config/log4j.properties`.
Operational tunability without a rebuild. `SystemLogger` reads
`<root>/config/log4j.properties`, falling back to `<root>/log4j.properties` so
already-installed images keep working. The `${rmls.home}/logs/` appender path stays.

**D5 — Demo flows and fixtures separate.** The four runnable demos and the datasets
they reference become `demo/flows/*.rmls` + `demo/data/*`; the era fixtures move to
test resources and are read through the classpath, not the working directory.

**D6 — The project-local Maven repo moves to `<repo>/.m2`.** `bootstrap` installs
there; every `mvn` invocation passes `-Dmaven.repo.local=.m2` from the repository
root. Rejected: keeping it under the module (it moves with every future module move)
and `build/m2` (loses the default `target/` convention for no gain).

**D7 — Restructure before the first push.** The repository has no remote yet. Landing
this before publishing means the public history starts with the final layout instead
of carrying a large move commit shortly after v1.0. Sequencing: merge
`fix/pre-publish-hygiene` into `main`, cut `refactor/repository-structure`, land the
three commits below, then push once.

**D8 — Third-party code lives in `thirdparty/`, not under `src/` and not in
`vendor/`.** The 17 vendored jars and the vendored REngine sources share one category
directory: `thirdparty/*.jar` and `thirdparty/src/java/org/rosuda/REngine/…`, with
`build-helper` adding the latter as a source root and as a resource include for the
licence. This keeps `src/` at exactly `{main, test}`. Rejected: `src/vendor/java`
and `src/main/rosuda` (both re-introduce a third child under `src`, and
`src/main/rosuda` breaks the `java`/`resources` assumption IDEs and Maven make about
`src/main`); `vendor/` (Go/Node/Rust idiom, and the build already speaks
`thirdparty` — `bootstrap` installs every jar with `groupId=com.thirdparty`);
`lib/` (collides with the packaged image's runtime library directory).

## Target layout

```
/
├─ pom.xml                                  (was src/rmls/pom.xml)
├─ LICENSE  README.md  THIRD-PARTY-NOTICES.md
├─ .gitignore  .gitattributes  .editorconfig
├─ src/
│  ├─ main/java/com/rm/app/…                (unchanged content)
│  ├─ main/resources/
│  │  ├─ com/rm/config/*.properties         (unchanged)
│  │  ├─ com/rm/images/*                    (unchanged)
│  │  └─ themes/{Default,2,3,4}.theme
│  └─ test/
│     ├─ java/com/rm/app/…
│     └─ resources/flows/{*.rmls,Test11/**}
├─ thirdparty/
│  ├─ *.jar                                 (was thirdparty/, one level up)
│  └─ src/java/org/rosuda/REngine/…         (+ LICENSE, package-info)
├─ demo/
│  ├─ flows/{alumni,Audit,Enquirer,X4capital}.rmls
│  └─ data/{Audit,Enquirer,X4capital,alumni1,GradRate1}.txt
├─ config/log4j.properties
├─ packaging/app.ico
├─ r/setup-r-packages.R                     (was src/main/r/)
├─ scripts/{bootstrap.bat,bootstrap.sh,build-win.cmd}
├─ tools/{MakeTheme.java,generate-artwork.py}
├─ screenshots/{README.md,rml-studio-ss-01.jpg}
└─ docs/superpowers/specs/…                 (this document)

ignored: target/  dist/  .m2/  cache/  logs/  rmflow/  _F.LOCK  *.log  *-win.jar
```

## Move map

| From | To | Notes |
|---|---|---|
| `src/rmls/pom.xml` | `pom.xml` | `build-helper` source path becomes `thirdparty/src/java` |
| `src/rmls/src/main/java` | `src/main/java` | pure move |
| `src/rmls/src/main/resources` | `src/main/resources` | pure move |
| `src/rmls/src/test/java` | `src/test/java` | pure move |
| `src/rmls/src/rosuda/java` | `thirdparty/src/java` | D8; licence travels with the sources |
| `src/rmls/src/main/r/setup-r-packages.R` | `r/setup-r-packages.R` | not compiled; not a source root |
| `src/rmls/Test/**` | `src/test/resources/flows/**` | 8 files incl. `Test11/` |
| `src/rmls/data/my/*.rmls` | `demo/flows/` | 4 files |
| `src/rmls/data/my/{Audit,Enquirer,X4capital,alumni1}.txt` | `demo/data/` | referenced by the demo flows |
| `src/rmls/data/my/GradRate1.txt` | `demo/data/` | referenced by the `GradRate` fixture |
| `src/rmls/{Default,2,3,4}.theme` | `src/main/resources/themes/` | D3 |
| `src/rmls/log4j.properties` | `config/log4j.properties` | D4 |
| `src/rmls/app.ico` | `packaging/app.ico` | now passed to jpackage |
| `src/rmls/thirdparty/*.jar` | `thirdparty/` | same directory name, one level up |
| `src/rmls/bootstrap.bat`, `bootstrap.sh`, `build-win.cmd` | `scripts/` | root-relative `cd` |
| `src/rmls/.m2` | `.m2` | ignored; re-created by bootstrap |

Deleted as unreferenced (git history retains them): `src/rmls/data/myd/**`
(duplicate datasets), `src/rmls/data/my/*.xml` (era XML exports), and
`src/rmls/data/my/{PGATour,GradRate}.txt`.

Generated output is not migrated: `src/rmls/target/`, `src/rmls/dist-win/`,
`src/rmls/cache/`, `src/rmls/logs/` and `src/rmls/rmls-1.0.0-win.jar` are
discarded and re-created at the new paths.

## Code changes

1. **`RMAppContext.looksLikeRoot`** — markers become `pom.xml`, `demo`,
   `rmflow`, `config/log4j.properties`. `data/my` is removed as a marker (the folder
   no longer exists). Walk depth of 4 is retained.
2. **`AppPaths` / `RDataImportComponent`** — no code change; the shipped demo flows
   store `demo/data/<file>.txt`, which resolves under the root exactly as
   `data/my/<file>.txt` did. The four flow files are rewritten in place.
3. **`SystemLogger`** — resolve `<root>/config/log4j.properties`, else
   `<root>/log4j.properties`; `System.setProperty("rmls.home", …)` is unchanged.
4. **`RMApp`** — before `UIManager.setLookAndFeel`, load the theme URL
   `RMApp.class.getResource("/themes/Default.theme")` through the `Theme.loadTheme`
   style loop already used by `tools/MakeTheme.java`. Failure is non-fatal: fall
   back to TinyLaF's own search.
5. **`RmlsProbeIT.decodeRoundTrip`** — read the fixture through
   `RmlsProbeIT.class.getResourceAsStream("/flows/…")` instead of
   `new File("Test/…")`. The stripped copy still goes to `target/` for
   `RMXMLLoader.loadXML`. Eight literals change.
6. **`AppPathsProbeIT`** — the root-marker row asserts `demo/` instead of `data/my`;
   add a row asserting `config/log4j.properties` is found at the resolved root.

## Build and packaging

`scripts/build-win.cmd` changes:

- `cd /d "%~dp0.."` (repository root) instead of `%~dp0`.
- `mvn -Dmaven.repo.local=.m2 package`; jar copied to `dist/rmls-1.0.0-win.jar`.
- jpackage `--input dist\stage`, `--dest dist`, `--icon packaging/app.ico`.
- Stage `rmls-1.0.0-win.jar` + `thirdparty/` only (manifest `Class-Path` is relative
  to the jar).
- After jpackage, copy `demo/` and `config/` to `dist\RMLStudio\`, create
  `dist\RMLStudio\logs` and `rmflow\My Flows`, and seed the four demo flows if
  absent. Themes travel inside the jar and are not copied. The existing user-flow
  backup/restore guard and the "target is in use" guard stay.

`scripts/bootstrap.bat` / `scripts/bootstrap.sh`:

- `cd` to the repository root, `REPO="<root>/.m2"`, install from `thirdparty/*.jar`,
  copy reload4j into `thirdparty/` as today.

`pom.xml`:

- No dependency changes. `finalName` stays `rmls-1.0.0`.
- `build-helper:add-source` points at `thirdparty/src/java`;
  `build-helper:add-resource` includes
  `thirdparty/src/java/org/rosuda/REngine/LICENSE`.
- Theme files are picked up by the existing resource copy (no plugin change).

## Repository metadata

- **`.gitignore`**: `target/`, `dist/`, `.m2/`, `cache/`, `logs/`, `rmflow/`,
  `_F.LOCK`, `*.log`, `*-win.jar`.
- **`.gitattributes`**: unchanged patterns; `*.rmls text eol=lf` retained.
- **CI** (`.github/workflows/build.yml`): `scripts\bootstrap.bat`;
  `mvn -Dmaven.repo.local=.m2 -B package` and `-B verify` from the root (no `-f`).
  R setup step unchanged.
- **README**: Getting started (`scripts\bootstrap.bat`,
  `mvn -Dmaven.repo.local=.m2 package`, `java -jar target\rmls-1.0.0.jar`),
  demo-flow paths (`demo\flows`), repository-layout table, and the
  "where the app looks for its files" section (markers).
- **THIRD-PARTY-NOTICES.md**: the jar path is unchanged (`thirdparty/`); the
  `org.rosuda.REngine` row's source path becomes `thirdparty/src/java`.

## Risks

| Risk | Mitigation |
|---|---|
| Demo flows store data paths inside the flow file; a wrong rewrite breaks the demos | Rewrite all four, then run the full suite and open each demo in the built image before pushing |
| Theme style id is a TinyLaF internal (`3` in its own code) | Use the same `Theme.loadTheme` loop `tools/MakeTheme.java` uses, and check the image visually |
| Moving the module changes the resolved application root in dev | `looksLikeRoot` markers updated in the same commit; `AppPathsProbeIT` asserts `pom.xml` + `demo` at the resolved root |
| jpackage `--icon` rejects a 16×16 ICO or renders it blurred | The file is a valid ICO; if the exe icon looks poor, that is a separate artwork task (the roadmap already has one) |
| Windows path length in the image | The move shortens every path by one level |
| `RmlsProbeIT` fixture read changes from file to classpath | Failsafe copies `src/test/resources` to `target/test-classes`, so `/flows/…` resolves in the probe JVM |
| `build-helper` source/resource paths change with the REngine move | Single plugin entries; verified by the jar containing the REngine classes and `org/rosuda/REngine/LICENSE` |

## Verification

Each commit must leave the build green; the second commit additionally rebuilds and
launches the image.

1. `git ls-files | grep -c '^src/rmls'` → `0`; `git status` clean;
   `ls src` → `main test` only.
2. `mvn -Dmaven.repo.local=.m2 -B verify` → **49 tests, 0 failures, 0 errors**
   (all 9 `*ProbeIT` classes; needs R + `sem`/`car`/`Rserve`).
3. `unzip -l target/rmls-1.0.0.jar` → contains `themes/Default.theme`,
   `org/rosuda/REngine/LICENSE`, and no `log4j.properties`.
4. `scripts\build-win.cmd app-image` → `dist\RMLStudio\` contains `app\` (jar +
   thirdparty + cfg), `runtime\`, `demo\`, `config\`, `rmflow\`, `logs\`,
   `RMLStudio.exe`.
5. Launch `dist\RMLStudio\RMLStudio.exe` from `C:\Windows\Temp` → log appears at
   `dist\RMLStudio\logs\rml-studio.log`, no `logs\` appears in `C:\Windows\Temp`,
   and the theme is the RML variant.
6. Open `alumni` from the flow tree and run it → green (proves the rewritten
   `demo/data/alumni1.txt` path resolves).

## Rollout

1. `refactor(repo): move the Maven module to the repository root`
   — pure `git mv` for `pom.xml`, `src/`, plus the mechanical edits to scripts, CI,
   README and `.gitignore`. No behaviour change; suite must stay 49/49.
2. `refactor(assets): separate runtime assets by lifecycle`
   — themes/resources + explicit load, `config/`, `demo/`, test-resource fixtures,
   `thirdparty/` (jars + REngine source), `packaging/`, dead-asset deletion, marker
   and probe updates, demo-flow rewrite, image staging.
3. `docs: describe the repository layout`
   — README layout table, app-root section, third-party notice paths.

Then merge to `main` and push once (D7).

## Open for review

Two calls were made without your answer, and are easy to reverse:

- **D7 (restructure before the first push)** — chosen so the published history starts
  clean. The alternative is to publish v1.0 from the current layout and restructure
  in v1.1.
- **Theme files** — all four are kept in `themes/` (20 KB) because
  `tools/MakeTheme.java` generates them and a theme picker is plausible. Dropping
  `2/3/4.theme` would remove three unreferenced files.
