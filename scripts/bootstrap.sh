#!/usr/bin/env bash
# One-time bootstrap: installs the vendored thirdparty jars into the project-local Maven repo
# (<repo>/.m2) so the reactor can resolve them, and copies the reload4j jar into thirdparty/
# so the shipped/runtime classpath equals the jar manifest's Class-Path (classpath gate).
set -euo pipefail
cd "$(dirname "$0")/.."
MVN=${MVN:-mvn}
REPO="$PWD/.m2"
inst () { # file-in-thirdparty artifactId version
  "$MVN" -q install:install-file -Dmaven.repo.local="$REPO" \
         -Dfile="thirdparty/$1" -DgroupId=com.thirdparty \
         -DartifactId="$2" -Dversion="$3" -Dpackaging=jar
}
inst jgraph-1.0.jar                          jgraph                          1.0
inst l2fprod-common-all-1.0.jar              l2fprod-common-all              1.0
inst l2fprod-common-buttonbar-1.0.jar        l2fprod-common-buttonbar        1.0
inst l2fprod-common-directorychooser-1.0.jar l2fprod-common-directorychooser 1.0
inst l2fprod-common-fontchooser-1.0.jar      l2fprod-common-fontchooser      1.0
inst l2fprod-common-outlookbar-1.0.jar       l2fprod-common-outlookbar       1.0
inst l2fprod-common-sandbox-1.0.jar          l2fprod-common-sandbox          1.0
inst l2fprod-common-shared-1.0.jar           l2fprod-common-shared           1.0
inst l2fprod-common-sheet-1.0.jar            l2fprod-common-sheet            1.0
inst l2fprod-common-springrcp-1.0.jar        l2fprod-common-springrcp        1.0
inst l2fprod-common-tasks-1.0.jar            l2fprod-common-tasks            1.0
inst l2fprod-common-totd-1.0.jar             l2fprod-common-totd             1.0
inst tinylaf-1.0.jar                         tinylaf                         1.0
inst IKExpression2.0-1.0.jar                 IKExpression2.0                 1.0
inst swing-layout-1.0.jar                    swing-layout                    1.0
inst grappa1_2-1.0.jar                       grappa1_2                       1.0
# reload4j: fetch into .m2 from Central, then ship it too (thirdparty/ = 17 jars)
"$MVN" -q -Dmaven.repo.local="$REPO" dependency:get -Dartifact=ch.qos.reload4j:reload4j:1.2.25
cp "$REPO/ch/qos/reload4j/reload4j/1.2.25/reload4j-1.2.25.jar" thirdparty/
echo "bootstrap complete"
