# RML Studio — rml-studio

_RML Studio (RMLS) 1.0 — a Java Swing machine-learning and statistics workbench driving R, revived from the 2008 archive, rebuilt on JDK 25 LTS + R 4.x._

![RML Studio 1.0 — the X4capital research flow running end-to-end](screenshots/rml-studio-ss-01.jpg)

RML Studio is a desktop application for building visual research flows: import data,
wire it through equation and estimation components (OLS, GLM, GLS, SEM), evaluate the
fit against thresholds, and produce explanations — all executed by a real R engine
attached out-of-process via **Rserve**. Windows-desktop-first, like its predecessor.

> **Lineage.** RML Studio began life as **r-java-ml-statistics-prototype** (the
> "RM 4Es" workbench) — a 2008 prototype built on Java 5, Swing/JGraph and R 2.7 over
> JRI, which is now **archived**. This repository is RML Studio **revived** from that
> archive: the same application ported in-place to **JDK 25 LTS** with R 4.x attached
> through the REngine/Rserve API, behaviour preserved, then progressively modernized.
> The project tracks new Java LTS releases for as long as the Swing desktop stack is
> supported. Flow files carry the new **`.rmls`** extension; the Java package lineage
> (`com.rm.*`) is intentionally preserved — the flow format encodes class names, so the
> packages are load-bearing for file compatibility.

> **No account, no server, no telemetry.** RML Studio runs entirely against your local
> R installation — nothing phones home.

## Features

- Visual research-flow canvas: drag components, wire edges, run the chain end-to-end
- Data import (CSV / tab-separated) with automatic numeric-variable discovery
- Estimation models: simple/multiple linear regression (OLS), GLM, GLS, SEM with
  path diagrams (Grappa rendering; requires Graphviz on PATH)
- Evaluation components: R-square, P-value, HAT, Durbin-Watson, Cook's distance and
  more, each with user-set pass thresholds
- Explanation components: standard and customized regression explanations
- R console window, R command history, text and graph output windows
- Four runnable demo flows ship in `src/rmls/data/my/` — open one from the flow tree
  and press ▶; no configuration needed

## Getting started

Prerequisites: **Windows 10+**, the **JDK 25** (Temurin recommended), and **R 4.x**
with the `Rserve`, `sem` and `car` packages.

```bat
git clone https://github.com/harryho/rml-studio.git
cd rml-studio
src\rmls\bootstrap.bat        &rem installs the vendored jars into src\rmls\.m2
mvn -f src\rmls\pom.xml -Dmaven.repo.local=src\rmls\.m2 -q package
java -jar src\rmls\target\rmls-1.0.0.jar
```

`bootstrap.bat` installs the era jars into a **project-local** Maven repo, so
every `mvn` invocation must point at it with `-Dmaven.repo.local=src\rmls\.m2`
(`build-win.cmd` and CI already do). The build enforces JDK 25 and Maven 3.9+.

Or produce a packaged desktop image (jpackage app-image, bundles the runtime):

```bat
cd src\rmls
build-win.cmd app-image
dist-win\RMLStudio\RMLStudio.exe
```

The R packages install with one command (era-pinned versions for reproducible
statistics):

```bat
Rscript src\rmls\src\main\r\setup-r-packages.R
```

### Demo flows

`src\rmls\data\my\` ships four flows that run without any manual configuration:
**alumni**, **Audit**, **Enquirer** and **X4capital**. Open a flow from the tree,
press ▶, and the log pane shows the imported data, the fitted model, and the
threshold verdicts. The data files live beside them in `data\my\`, and the flows reference
them by portable relative paths resolved against the application root —
the demos run untouched on any machine.

## Run the tests

The suite is a golden-master backbone: 49 probe rows (bridge, console round-trip,
I/O persistence, OLS/GLM/GLS/SEM estimations, 12 evaluation statistics, explanations,
flow validation, plus 7 portability rows for the application root) asserting
era-recorded values.

```bat
mvn -f src\rmls\pom.xml -Dmaven.repo.local=src\rmls\.m2 -B verify
```

One command runs all 49 rows (the failsafe plugin binds `*ProbeIT` to
`verify`; `mvn package` stays engine-free). The estimation probes need R +
Rserve + the pinned packages from `setup-r-packages.R` — make sure
`R_LIBS_USER` points at the library the setup script created. Skip probes
locally with `-DskipITs`; CI runs the full suite on its own runner.

### Where the application looks for its files

At start-up the app resolves one **application root**: `RMLS_HOME` if set,
otherwise the first ancestor of the jar (or `target/classes`) that carries a
root marker — `pom.xml`, `data/my`, `rmflow/` or `log4j.properties` — otherwise
the working directory. Data, flows, logs, the theme and `log4j.properties` all
resolve against that single root, so a `java -jar` run and the packaged image
behave the same way. Set `RMLS_HOME` to point the app at a different root.

## Repository layout

| Path | Purpose |
|---|---|
| `src/rmls/` | The application (single Maven project, Swing + Rserve) |
| `src/rmls/thirdparty/` | Vendored era jars (installed to the local repo by the bootstrap script) |
| `src/rmls/data/` | Runnable demo flows and their datasets (`my/`, `myd/`) |
| `src/rmls/Test/` | Golden flow fixtures used by the persistence probes |
| `src/rmls/src/main/r/` | R package setup script (era pins) |
| `src/rmls/src/test/` | The probe suite (49 rows, run by `mvn verify`) |
| `src/rmls/build-win.cmd` | Windows build + jpackage app-image packaging |
| `tools/` | Development helpers (artwork generator) |
| `.github/workflows/` | CI: build and test on Windows runners (manual trigger) |
| `screenshots/` | Desktop captures |

## Engineering roadmap

The codebase is being modernized in deliberate phases (tracking in this order):

1. **Portability** — ~~resolve demo data relative to the application root~~
   **done**: flows ship relative paths (`data/my/…`), resolved against the
   application root (marker walk from the jar, `RMLS_HOME` override, CWD
   fallback) at import time; a fresh image on any machine runs the demos
   untouched.
2. **Defect ledger** — fix the parameter-dialog null-write hazard (opening a dialog
   and confirming clears pre-written variable lists in the live graph).
3. **Walkthrough completion** — exercise the low-traffic surfaces carried from the
   port verification (new-flow guide, print, customized explanation, SEM diagram).
4. **Artwork completion** — redraw the remaining generic era UI glyphs.
5. **Cross-platform** — macOS jpackage image; Linux GUI walkthrough; Graphviz
   integration notes for the path-diagram window.

## License

This project is licensed under the MIT License — Copyright (c) 2008-2026 Harry Ho.

Third-party components redistributed with this project keep their own licenses and
are documented in [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).
