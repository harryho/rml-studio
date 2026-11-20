# Third-party notices

RML Studio redistributes a small set of era libraries it depends on. Each keeps its
own license; the table records the upstream project and the license under which the
redistributed copy was received (and remains available inside each jar).

| Component | Upstream | License | Used for |
|---|---|---|---|
| `jgraph` | JGraph 5 (Java graph visualization) | BSD-style (as distributed in the jar) | Flow canvas graph editing |
| `l2fprod-common-*` (9 jars) | L2FProd Common Components | LGPL (as distributed) | Task panes, directory/font choosers, outlook bar |
| `tinylaf` | TinyLaF 1.3.8 (Swing look-and-feel) | LGPL (as distributed) | Application look-and-feel |
| `IKExpression2.0` | IK Expression | LGPL (as distributed) | Evaluation-logic expression parsing |
| `swing-layout` | Swing Layout Extensions | LGPL (as distributed) | Form layout helpers |
| `grappa1_2` | Grappa 1.2 (graph rendering) | BSD-style (as distributed) | SEM path-diagram window |
| `org.rosuda.REngine` (vendored **source**, `src/rmls/src/rosuda/java`) | REngine client (Rserve project, www.rforge.net/Rserve, Simon Urbanek) | LGPL 2.1-or-later (see the LICENSE file in the package) | The REngine API the R bridge is written against; bundled with the 2008 prototype, redistributed unmodified |
| `reload4j` | reload4j 1.2.25 (Apache log4j 1.2 maintenance fork) | Apache License 2.0 | Logging (Maven dependency, not vendored) |

Runtime dependencies that are **not** redistributed and are installed by the user:

| Component | License | Purpose |
|---|---|---|
| R (The R Foundation) | GPL-2.0 \| GPL-3.0 | The statistical engine, attached out-of-process |
| Rserve | GPL-2.0 \| GPL-3.0 | The R server (installed with the R packages, not redistributed) |
| `sem`, `car`, `nlme` R packages | GPL-2.0 \| GPL-3.0 | Era-pinned statistical routines |
| Graphviz (optional) | EPL-1.0 | Layout for the SEM path-diagram window |

The vendored jars under `src/rmls/thirdparty/` are redistributed unchanged from their
2008-era distributions. Where the license text is bundled inside the jar, that text
governs. This project's own code is MIT-licensed (see [LICENSE](LICENSE)).
