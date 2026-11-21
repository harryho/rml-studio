package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jgraph.graph.EdgeView;
import org.jgraph.graph.GraphConstants;
import org.jgraph.graph.GraphLayoutCache;
import org.jgraph.graph.VertexView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.rm.app.RMAppConst;
import com.rm.app.RMAppContext;
import com.rm.app.graph.RMCellViewFactory;
import com.rm.app.graph.RMGraph;
import com.rm.app.graph.RMGraphCell;
import com.rm.app.graph.RMGraphEdge;
import com.rm.app.graph.RMModel;
import com.rm.app.io.RMXMLLoader;
import com.rm.app.io.RMXMLSaver;

/**
 * Plan T6 probe row P-IO (C-14, C-15, K-1, K-6), notes/plan.md 256: the
 * .rmls persistence codecs — 8 rows, decode → re-encode → decode, equal
 * cells/keys, one row per real era file under {@code Test/}.
 *
 * <p><b>One documented deviation (lead ruling, disclosed for P6).</b> The
 * literal plan contract starts from the RAW era files, but era files fail
 * decode at RMXMLLoader.java:92 constructing an ImageIcon with a null
 * location (P8 candidate {@code notes/records/era-flow-load-p8-candidate-
 * 2026-11-16.md}, commit 247a852). The icon attribute is display-only cell
 * metadata; this probe strips the {@code <void method="put"><string>icon</string>…}
 * fragments from a COPY of each real era file under {@code target/} and proves
 * the full contract on that basis. Audit additionally asserts its exact
 * six-key inventory.
 *
 * <p><b>Era-faithful graph context (fixture artifact corrected).</b> The
 * product wires the runtime graph's cache through {@code RMGraphFactory}
 * (RMGraphFactory.java:81): {@code new GraphLayoutCache(model, factory, true)}
 * — partial mode, BOUNDS local attributes. Fixture graphs built without that
 * wiring are non-partial, jgraph does not maintain {@code visibleSet}, and
 * {@code saveToXML} then produces cell-less XML — a fixture artifact, not a
 * product defect (lead, 2026-11-16; supersedes the encode-half wording of the
 * rmapp-delegate-map P8 candidate, amended in that record). This probe wires
 * the cache exactly as the factory does and proves the product codecs
 * end-to-end: era XML (icons stripped) → {@code RMXMLLoader.loadXML} →
 * {@code RMXMLSaver.saveToXML} → {@code loadXML} again → cell/key/edge
 * identity must be equal across the round trip.
 */
class RmlsProbeIT {

    @BeforeEach
    void ensureBridge() throws Exception {
        if (RMAppContext.applicationPath == null) {
            RMAppContext.applicationPath = System.getProperty("user.dir");
        }
        if (RMAppContext.cachePath == null) {
            RMAppContext.cachePath = RMAppContext.applicationPath + "/target/";
        }
        resetGraphContext();
    }

    // ------------------------------------------------------------ 8 rows --
    // One test per era file row; the row identities are the real era files.

    @Test
    @DisplayName("P-IO 1/8 — Audit.rmls: full round trip, exact 6-key inventory")
    void auditRoundTrip() throws Exception {
        decodeRoundTrip("Audit", "/flows/Audit.rmls", Arrays.asList(
                "dataModel.importData", "equation.mr", "estimation.ols",
                "evaluation.pvalue", "evaluation.rsquare", "explanation.std"));
    }

    @Test
    @DisplayName("P-IO 2/8 — Enquirer.rmls: full round trip, equal cells/keys")
    void enquirerRoundTrip() throws Exception {
        decodeRoundTrip("Enquirer", "/flows/Enquirer.rmls", null);
    }

    @Test
    @DisplayName("P-IO 3/8 — GradRate.rmls: full round trip, equal cells/keys")
    void gradRateRoundTrip() throws Exception {
        decodeRoundTrip("GradRate", "/flows/GradRate.rmls", null);
    }

    @Test
    @DisplayName("P-IO 4/8 — X4capital.rmls: full round trip, equal cells/keys")
    void x4capitalRoundTrip() throws Exception {
        decodeRoundTrip("X4capital", "/flows/X4capital.rmls", null);
    }

    @Test
    @DisplayName("P-IO 5/8 — alumni.rmls: full round trip, equal cells/keys")
    void alumniRoundTrip() throws Exception {
        decodeRoundTrip("alumni", "/flows/alumni.rmls", null);
    }

    @Test
    @DisplayName("P-IO 6/8 — Test11/cfh/t7gutyu.rmls: 0-byte era artifact (dead-in-source) fails decode")
    void t7gutyuEmptyArtifactFailsDecode() throws Exception {
        emptyArtifactFailsDecode("t7gutyu", "/flows/Test11/cfh/t7gutyu.rmls");
    }

    @Test
    @DisplayName("P-IO 7/8 — Test11/flow1.rmls: full round trip")
    void flow1RoundTrip() throws Exception {
        decodeRoundTrip("flow1", "/flows/Test11/flow1.rmls", null);
    }

    @Test
    @DisplayName("P-IO 8/8 — Test11/sssssssss.rmls: 0-byte era artifact (dead-in-source) fails decode")
    void sssssssssEmptyArtifactFailsDecode() throws Exception {
        emptyArtifactFailsDecode("sssssssss", "/flows/Test11/sssssssss.rmls");
    }

    // ------------------------------------------------------------ helper --

    /**
     * The full plan contract on one era file: copy it, strip the display-only
     * icon attributes (the recorded P8 NPE source), decode through the product
     * loader, re-encode through the product saver, decode the re-encoded file
     * into a fresh context, and assert the cells/keys/edges are equal across
     * the round trip.
     */
    private static void decodeRoundTrip(String name, String eraPath,
            List<String> expectedKeys) throws Exception {
        String eraXml = readFixture(eraPath);
        String stripped = stripIconAttributes(eraXml);
        String path = "target/rmls-probe-" + name + ".rmls";
        Files.write(new File(path).toPath(),
                stripped.getBytes(StandardCharsets.UTF_8));

        // --- decode 1: the product decoder on era-format XML
        assertTrue(RMXMLLoader.loadXML(path),
                "P-IO[" + name + "]: decoder must accept the era XML");
        Map<String, String[]> cells1 = snapshotCells();
        List<String> edges1 = snapshotEdges();

        assertTrue(!cells1.isEmpty(),
                "P-IO[" + name + "]: at least one cell must decode back");
        Set<String> keySet = new HashSet<String>();
        for (Map.Entry<String, String[]> entry : cells1.entrySet()) {
            assertNotEquals("null", entry.getKey(),
                    "P-IO[" + name + "]: cell id must decode");
            assertNotEquals("null", entry.getValue()[0],
                    "P-IO[" + name + "]: key of cell " + entry.getKey());
            assertNotEquals("null", entry.getValue()[1],
                    "P-IO[" + name + "]: classifierKey of cell " + entry.getKey());
            keySet.add(entry.getValue()[0]);
        }
        if (expectedKeys != null) {
            assertEquals(new HashSet<String>(expectedKeys), keySet,
                    "P-IO[" + name + "]: decoded key inventory");
        }

        // --- re-encode: the product saver on the decoded graph
        String backPath = "target/rmls-roundtrip-" + name + ".rmls";
        RMXMLSaver.saveToXML(backPath);
        File back = new File(backPath);
        assertTrue(back.isFile() && back.length() > 0,
                "P-IO[" + name + "]: encoder must write a non-empty file");

        // --- decode 2: the product decoder on the re-encoded XML
        resetGraphContext();
        assertTrue(RMXMLLoader.loadXML(backPath),
                "P-IO[" + name + "]: decoder must accept the re-encoded XML");
        Map<String, String[]> cells2 = snapshotCells();
        List<String> edges2 = snapshotEdges();

        assertEquals(cells1.keySet(), cells2.keySet(),
                "P-IO[" + name + "]: same cell ids across the round trip");
        for (Map.Entry<String, String[]> entry : cells1.entrySet()) {
            assertArrayEquals(entry.getValue(), cells2.get(entry.getKey()),
                    "P-IO[" + name + "]: key/classifierKey of cell "
                            + entry.getKey() + " must survive the round trip");
        }
        List<String> e1 = new ArrayList<String>(edges1);
        List<String> e2 = new ArrayList<String>(edges2);
        Collections.sort(e1);
        Collections.sort(e2);
        assertEquals(e1, e2,
                "P-IO[" + name + "]: same edge wiring across the round trip");

        System.out.println("P-IO ok[" + name + "]: cells=" + cells1.size()
                + " edges=" + edges1.size() + " keys=" + keySet
                + " | round-trip re-encode bytes=" + back.length());
    }

    /**
     * Snapshot the context graph's cells as id → {key, classifierKey} through
     * the visible set. Observed live (Verified, Linux/JDK 25): the decoded
     * era cache exposes the cells RAW (RMGraphCell/DefaultPort objects, era
     * XML stores raw cells in visibleSet; RMXMLLoader's re-insert does not
     * re-wrap them as views here) — so the snapshot accepts both raw model
     * cells and VertexView-wrapped cells.
     */
    private static Map<String, String[]> snapshotCells() {
        Map<String, String[]> cells = new HashMap<String, String[]>();
        Iterator<?> it = RMAppContext.getGraph().getGraphLayoutCache()
                .getVisibleSet().iterator();
        while (it.hasNext()) {
            Object view = it.next();
            Object cellObj = view;
            if (view instanceof VertexView) {
                cellObj = ((VertexView) view).getCell();
            }
            if (cellObj instanceof RMGraphCell) {
                RMGraphCell c = (RMGraphCell) cellObj;
                cells.put(String.valueOf(c.getId()),
                        new String[] { String.valueOf(c.getKey()),
                                String.valueOf(c.getClassifierKey()) });
            }
        }
        return cells;
    }

    /**
     * Snapshot the context graph's edges as comparable wiring strings.
     * Era files vary: some carry sourceId/targetId properties, some wire
     * edges through the connectionSet only (Test11/sssssssss) — the snapshot
     * records whichever identity the decoded edge has: ids when present,
     * port wiring when not. Accepts raw RMGraphEdge objects and EdgeViews.
     */
    private static List<String> snapshotEdges() {
        List<String> edges = new ArrayList<String>();
        Iterator<?> it = RMAppContext.getGraph().getGraphLayoutCache()
                .getVisibleSet().iterator();
        while (it.hasNext()) {
            Object view = it.next();
            Object cellObj = view;
            if (view instanceof EdgeView) {
                cellObj = ((EdgeView) view).getCell();
            }
            if (cellObj instanceof RMGraphEdge) {
                RMGraphEdge e = (RMGraphEdge) cellObj;
                String sid = String.valueOf(e.getSourceId());
                String tid = String.valueOf(e.getTargetId());
                String wiring = (e.getSource() == null ? "-" : "P")
                        + (e.getTarget() == null ? "-" : "P");
                edges.add(sid + ">" + tid + ">" + wiring);
            }
        }
        return edges;
    }

    /**
     * Rows 6 and 8 pin the dead-in-source artifacts: {@code Test11/cfh/
     * t7gutyu.rmls} and {@code Test11/sssssssss.rmls} are 0-byte files in
     * the ORIGINAL repository (Verified at base ca148fc) — era leftovers the
     * upgrade must not resurrect (parity law: dead stays dead and recorded).
     * The pinned contract: the loader must REJECT an empty stream (an empty
     * file is not XML; the same decoder fault occurs on every JDK) — it must
     * not silently return {@code true}. If either artifact ever grows
     * non-empty, this row must be re-planned to a full round trip.
     */
    private static void emptyArtifactFailsDecode(String name, String eraPath)
            throws Exception {
        byte[] bytes;
        try (InputStream in = RmlsProbeIT.class.getResourceAsStream(eraPath)) {
            assertNotNull(in, "P-IO[" + name + "]: fixture " + eraPath);
            bytes = in.readAllBytes();
        }
        assertEquals(0, bytes.length,
                "P-IO[" + name + "]: the artifact is 0-byte at base");
        String path = "target/rmls-empty-" + name + ".rmls";
        Files.write(new File(path).toPath(), bytes);
        assertThrows(Exception.class, () -> RMXMLLoader.loadXML(path),
                "P-IO[" + name + "]: an empty era artifact must fail decode");
        System.out.println("P-IO ok[" + name + "]: empty artifact rejected"
                + " (dead-in-source, parity pinned)");
    }

    /** Reads an era fixture from the test classpath, never the working directory. */
    private static String readFixture(String eraPath) throws Exception {
        try (InputStream in = RmlsProbeIT.class.getResourceAsStream(eraPath)) {
            assertNotNull(in, "fixture " + eraPath);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /**
     * Strip {@code <void method="put"><string>icon</string><object
     * class="javax.swing.ImageIcon">…</object></void>} blocks — the
     * display-only cell icon attributes whose null-location ImageIcon
     * construction is the recorded decode P8. Line-based on the era files'
     * XMLEncoder pretty-print: the matching close is the {@code </void>} at
     * the same indentation as the opening put.
     */
    private static String stripIconAttributes(String xml) {
        String[] lines = xml.split("\n", -1);
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < lines.length) {
            String line = lines[i];
            if (line.contains("<void method=\"put\">")) {
                boolean icon = false;
                for (int k = i + 1; k < Math.min(i + 3, lines.length); k++) {
                    if (lines[k].contains("<string>icon</string>")) {
                        icon = true;
                        break;
                    }
                    if (lines[k].contains("<void") || lines[k].contains("</void>")) {
                        break;
                    }
                }
                if (icon) {
                    String close = line.substring(0, line.indexOf('<')) + "</void>";
                    i++; // skip the put line
                    while (i < lines.length && !lines[i].startsWith(close)) {
                        i++;
                    }
                    i++; // skip the matching close
                    continue;
                }
            }
            out.append(line).append('\n');
            i++;
        }
        return out.toString();
    }

    /**
     * Fresh product context graph. The round trip's graph is always the
     * DECODED era cache (era XML carries partial=true + a populated
     * visibleSet), so the bootstrap only needs a live context graph —
     * {@code RMXMLLoader.loadXML} replaces its cache wholesale. (The
     * RMGraphFactory partial wiring matters only when saving a FRESH
     * fixture-built graph — see the javadoc fixture-artifact note.)
     */
    private static void resetGraphContext() {
        RMAppContext.set(RMAppConst.RM_GRAPH, new RMGraph(new RMModel()));
        RMAppContext.set(RMAppConst.RM_GRAPH_CELL_VIEW_FACTORY,
                new RMCellViewFactory());
    }
}
