# RML Studio — rml-studio

_RML Studio (RMLS) 1.0 — a Java Swing machine-learning and statistics workbench driving R, revived from the 2008 archive, rebuilt on JDK 25 LTS + R 4.x._




![RML Studio 1.0 — the research ML flow running end-to-end](screenshots/rml-studio-ss-02.jpg)


![RML Studio 1.0 — the research ML flow running end-to-end](screenshots/rml-studio-ss-03.jpg)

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
- Four runnable demo flows ship in `demo/flows/` — open one from the flow tree
  and press ▶; no configuration needed

## Getting started

Prerequisites: **Windows 10+**, the **JDK 25** (Temurin recommended), and **R 4.x**
with the `Rserve`, `sem` and `car` packages.

```bat
git clone https://github.com/harryho/rml-studio.git
cd rml-studio
scripts\bootstrap.bat        &rem installs the vendored jars into .m2
mvn -Dmaven.repo.local=.m2 -q package
java -jar target\rmls-1.0.0.jar
```

`scripts\bootstrap.bat` installs the era jars into a **project-local** Maven repo
at the repository root (`\.m2`), so every `mvn` invocation must point at it with
`-Dmaven.repo.local=.m2` (`scripts\build-win.cmd` and CI already do). The build
enforces JDK 25 and Maven 3.9+.

Or produce a packaged desktop image (jpackage app-image, bundles the runtime):

```bat
scripts\build-win.cmd app-image
dist\RMLStudio\RMLStudio.exe
```

Build the image and launch the studio in one step (the launch keeps the console
attached, so the engine's output is visible; a `.rmls` path opens that flow):

```bat
scripts\run-win.cmd
scripts\run-win.cmd --no-build demo\flows\keras-abalone.rmls
```

`scripts\run-win.cmd` builds the app image (the same `app-image` target) and then
starts it; `--no-build` launches the image as it stands, `--build-only` builds and
stops. The launcher itself is copied into the image as `run-console.cmd`, so it
survives every rebuild.

The R packages install with one command (era-pinned versions for reproducible
statistics):

```bat
Rscript r\setup-r-packages.R
```

### Demo flows

`demo\flows\` ships four flows that run without any manual configuration:
**alumni**, **Audit**, **Enquirer** and **X4capital**. Open a flow from the tree,
press ▶, and the log pane shows the imported data, the fitted model, and the
threshold verdicts. The datasets live beside them in `demo\data\`, and the flows reference
them by portable relative paths resolved against the application root —
the demos run untouched on any machine.

## Run the tests

The suite is a golden-master backbone: 49 probe rows (bridge, console round-trip,
I/O persistence, OLS/GLM/GLS/SEM estimations, 12 evaluation statistics, explanations,
flow validation, plus 7 portability rows for the application root) asserting
era-recorded values.

```bat
mvn -Dmaven.repo.local=.m2 -B verify
```

One command runs all 49 rows (the failsafe plugin binds `*ProbeIT` to
`verify`; `mvn package` stays engine-free). The estimation probes need R +
Rserve + the pinned packages from `setup-r-packages.R` — make sure
`R_LIBS_USER` points at the library the setup script created. Skip probes
locally with `-DskipITs`; CI runs the full suite on its own runner.

### Where the application looks for its files

At start-up the app resolves one **application root**: `RMLS_HOME` if set,
otherwise the first ancestor of the jar (or `target/classes`) that carries a
root marker — `pom.xml`, `demo/`, `rmflow/` or `config/log4j.properties` — otherwise
the working directory. Demo data and flows, user flows (`rmflow/`), the session
log (`logs/`) and the logging configuration (`config/log4j.properties`) all
resolve against that single root; the UI theme travels inside the jar as a
classpath resource, so a `java -jar` run and the packaged image
behave the same way. Set `RMLS_HOME` to point the app at a different root.

## Repository layout

The Maven module lives at the repository root, so `src/` holds exactly the two
standard source roots:

| Path | Purpose |
|---|---|
| `pom.xml`, `src/main/` | The application (single Maven module, Swing + Rserve) |
| `src/main/resources/themes/` | TinyLaF themes, shipped as classpath resources |
| `src/test/` | The probe suite (49 rows, run by `mvn verify`) |
| `src/test/resources/flows/` | Golden flow fixtures used by the persistence probes |
| `thirdparty/` | Vendored era jars and the REngine sources (installed to `.m2` by the bootstrap script) |
| `demo/` | Runnable demo flows (`flows/`) and their datasets (`data/`) |
| `config/` | Shipped, user-editable runtime configuration (`log4j.properties`) |
| `packaging/` | Packaging inputs (application icon) |
| `r/` | R package setup script (era pins) |
| `scripts/` | Dev and build entry points (bootstrap, Windows build + jpackage app-image) |
| `tools/` | Development helpers (theme maker, artwork generator) |
| `docs/` | Design records |
| `.github/workflows/` | CI: build and test on Windows runners (manual trigger) |
| `screenshots/` | Desktop captures |

Generated output stays out of git: `target/`, `dist/`, `.m2/`, `cache/`,
`logs/`, `rmflow/`.

## Engineering roadmap

The codebase is being modernized in deliberate phases (tracking in this order):

1. **Portability** — ~~resolve demo data relative to the application root~~
   **done**: flows ship relative paths (`demo/data/…`), resolved against the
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
