package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.geom.Point2D;
import java.beans.XMLDecoder;
import java.io.BufferedInputStream;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;

import org.jgraph.graph.DefaultPort;
import org.junit.jupiter.api.Test;

import org.jgraph.graph.DefaultGraphCell;
import org.jgraph.graph.GraphLayoutCache;
import org.jgraph.graph.GraphConstants;

import com.rm.app.RMAppConst;
import com.rm.app.RMAppContext;
import com.rm.app.graph.RMCellViewFactory;
import com.rm.app.graph.RMGraph;
import com.rm.app.graph.RMGraphCell;
import com.rm.app.graph.RMGraphEdge;
import com.rm.app.graph.RMGraphFactory;
import com.rm.app.graph.RMModel;
import com.rm.app.RMResources;

/**
 * One-off repair harness (not part of the golden-master suite — name has no
 * ProbeIT segment, so failsafe's includes never pick it up; run explicitly
 * with -Dit.test=RepairFlowVisualsIT).
 *
 * The committed demo/flows/nnet-iris.rmls was authored with bare
 * {@code new RMGraphCell()} + setters (FlowProbeIT's fixture style): fully
 * correct semantically (classifierKey/key/dataMap/posX/posY/ports/edges —
 * validation, run, and pins all pass), but missing every VISUAL field era
 * flows carry (constructor label string, viewLabel, attributes map with
 * bounds/icon/opaque), so the palette-fresh GUI rendered six tiny blank
 * port squares.
 *
 * This harness harvests the semantics from the committed file via raw
 * XMLDecoder (the file is plain XMLEncoder output) and rebuilds every cell
 * through the product's own palette-drag factory
 * ({@link RMGraphFactory#createCell(Point2D, String, String, int, int)}),
 * which applies exactly what a user drag produces: label + attributes
 * (bounds/resize/opaque/icon) + name. Semantic fields are copied back; ids
 * are kept stable. The result is saved over the demo file with the product
 * saver and re-decoded for assertions.
 */
public class RepairFlowVisualsIT {

    private static final String FLOW = "demo/flows/nnet-iris.rmls";

    @Test
    void repairs() throws Exception {
        main(new String[0]);
    }

    /**
     * This harness rewrites a tracked demo file, so it only runs when the
     * caller asks for it explicitly:
     * {@code -Drmls.flow.rewrite=true}.
     */
    private static void requireRewriteConsent() {
        if (!"true".equalsIgnoreCase(System.getProperty("rmls.flow.rewrite"))) {
            throw new IllegalStateException(
                    "this harness rewrites " + FLOW + " - run it with -Drmls.flow.rewrite=true");
        }
    }

    public static void main(String[] args) throws Exception {
        requireRewriteConsent();
        if (RMAppContext.applicationPath == null) {
            RMAppContext.applicationPath = System.getProperty("user.dir");
        }
        // The app registers this bundle at startup; without it every
        // getString returns "" and the palette labels come out blank.
        RMResources.addBundle("com.rm.config.rmcomponent");

        // ---- harvest semantics from the committed file -----------------
        XMLDecoder d = new XMLDecoder(new BufferedInputStream(new FileInputStream(FLOW)));
        GraphLayoutCache oldCache = (GraphLayoutCache) d.readObject();
        d.close();
        List<DefaultGraphCell> oldRoots = new ArrayList<DefaultGraphCell>();
        for (Object o : oldCache.getVisibleSet()) {
            if (o instanceof DefaultGraphCell) {
                oldRoots.add((DefaultGraphCell) o);
            }
        }
        List<RMGraphCell> oldCells = new ArrayList<RMGraphCell>();
        List<RMGraphEdge> oldEdges = new ArrayList<RMGraphEdge>();
        for (DefaultGraphCell c : oldRoots) {
            if (c instanceof RMGraphCell) {
                oldCells.add((RMGraphCell) c);
            } else if (c instanceof RMGraphEdge) {
                oldEdges.add((RMGraphEdge) c);
            }
        }
        assertEquals(6, oldCells.size(), "six cells in the committed flow");
        assertEquals(5, oldEdges.size(), "five edges in the committed flow");

        RMGraphFactory factory = new RMGraphFactory();

        // ---- rebuild every cell through the palette-drag factory -------
        RMModel model = new RMModel();
        GraphLayoutCache cache = new GraphLayoutCache(model,
                new RMCellViewFactory(), true);
        RMGraph graph = new RMGraph(model);
        graph.setGraphLayoutCache(cache);

        List<DefaultGraphCell> fresh = new ArrayList<DefaultGraphCell>();
        for (RMGraphCell old : oldCells) {
            String key = old.getKey();
            String label = RMResources.getString(key + RMResources.SUFFIX_LABEL);
            assertFalse(label == null || label.isEmpty(),
                    "label resolves for " + key);
            String icon = RMResources.getString(key + RMResources.SUFFIX_ICON);
            assertFalse(icon == null || icon.isEmpty(),
                    "icon resolves for " + key);
            double px = old.getPosX() == null ? 0 : old.getPosX();
            double py = old.getPosY() == null ? 0 : old.getPosY();

            RMGraphCell cell = factory.createCell(new Point2D.Double(px, py),
                    label, icon, 30, 30);
            cell.setId(old.getId());
            cell.setKey(key);
            cell.setClassifierKey(old.getClassifierKey());
            cell.setName(old.getName());
            cell.setViewLabel(RMResources.getString(key
                    + RMResources.SUFFIX_VIEWLABEL));
            cell.setDataMap(old.getDataMap());
            cell.setFromDataCache(old.getFromDataCache());
            cell.setPosX(old.getPosX());
            cell.setPosY(old.getPosY());
            cell.setAllowsChildren(true);
            cell.add(new DefaultPort());
            fresh.add(cell);
        }

        // ---- rebuild the five chain edges ------------------------------
        for (RMGraphEdge oe : oldEdges) {
            RMGraphCell src = byId(oldCells, fresh, oe.getSourceId());
            RMGraphCell tgt = byId(oldCells, fresh, oe.getTargetId());
            RMGraphEdge e = new RMGraphEdge();
            e.setSource(src.getChildren().get(0));
            e.setTarget(tgt.getChildren().get(0));
            e.setSourceType(oe.getSourceType());
            e.setSourceId(oe.getSourceId());
            e.setTargetType(oe.getTargetType());
            e.setTargetId(oe.getTargetId());
            ((DefaultPort) e.getSource()).addEdge(e);
            ((DefaultPort) e.getTarget()).addEdge(e);
            fresh.add(e);
        }

        // ---- stage + save through the product path ---------------------
        RMAppContext.set(RMAppConst.RM_GRAPH, graph);
        cache.insert(fresh.toArray());

        String out = new java.io.File(FLOW).getAbsolutePath();
        com.rm.app.io.RMXMLSaver.saveToXML(out);

        // ---- verify: re-decode and assert era-shape visuals ------------
        XMLDecoder v = new XMLDecoder(new BufferedInputStream(new FileInputStream(FLOW)));
        GraphLayoutCache check = (GraphLayoutCache) v.readObject();
        v.close();
        int cells = 0;
        int labelled = 0;
        int withIcon = 0;
        for (Object o : check.getVisibleSet()) {
            if (o instanceof RMGraphCell) {
                cells++;
                RMGraphCell c = (RMGraphCell) o;
                assertNotNull(c.getViewLabel(), "viewLabel on " + c.getId());
                assertFalse(c.getViewLabel().isEmpty(),
                        "viewLabel non-empty on " + c.getId());
                labelled++;
                if (c.getAttributes() != null
                        && GraphConstants.getIcon(c.getAttributes()) != null) {
                    withIcon++;
                }
            }
        }
        assertEquals(6, cells, "six cells after roundtrip");
        assertEquals(6, labelled, "all cells carry viewLabel");
        assertEquals(6, withIcon, "all cells carry an icon attribute");
        System.out.println("RepairFlowVisualsIT ok: " + cells + " cells, "
                + labelled + " labelled, " + withIcon + " with icons");
    }

    private static RMGraphCell byId(List<RMGraphCell> oldCells,
            List<DefaultGraphCell> fresh, String id) {
        RMGraphCell old = null;
        for (RMGraphCell c : oldCells) {
            if (id.equals(c.getId())) {
                old = c;
                break;
            }
        }
        assertNotNull(old, "harvested cell for id " + id);
        int idx = oldCells.indexOf(old);
        return (RMGraphCell) fresh.get(idx);
    }
}
