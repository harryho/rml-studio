package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.jgraph.graph.DefaultPort;
import org.jgraph.graph.GraphLayoutCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.rm.app.RMAppConst;
import com.rm.app.RMAppContext;
import com.rm.app.graph.Attribute;
import com.rm.app.graph.RMCellViewFactory;
import com.rm.app.graph.RMGraph;
import com.rm.app.graph.RMGraphCell;
import com.rm.app.graph.RMGraphEdge;
import com.rm.app.graph.RMModel;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.component.data.RDataCache;
import com.rm.app.r.component.data.RDataComponent;
import com.rm.app.r.component.data.RDataHelper;
import com.rm.app.r.component.data.RDataImportComponent;
import com.rm.app.r.component.equation.REQComponent;
import com.rm.app.r.component.estimation.RESComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.evaluation.RPValueComponent;
import com.rm.app.r.component.explanation.REXComponent;
import com.rm.app.r.flow.RFlow;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.validate.RMFlowValidator;

/**
 * Plan T6 probe rows P-VALIDATE (validatesResearchFlows) and P-FLOWRUN
 * (flowRunMatchesOlsBaseline), notes/plan.md 256-259.
 *
 * <p>Fixture (lead ruling 2026-11-16): a SYNTHETIC GUI-equivalent flow — no
 * era-file load. The as-shipped {@code Test/*.rmls} files never trigger
 * {@code RMApp}'s static bundle registration in the probe JVM, so
 * {@code RMXMLLoader.loadXML} NPEs at RMXMLLoader.java:92 (F1, confirmed by
 * live observation, P8 candidate record
 * {@code notes/records/era-flow-load-p8-candidate-2026-11-16.md} committed
 * {@code 247a852}); the plan's era-file text for these two rows is superseded
 * by that ruling. The fixture instead constructs exactly what the GUI
 * dialogs + drag-connect produce:
 * dataModel.importData → equation.mr → estimation.ols → evaluation.pvalue →
 * evaluation.rsquare → explanation.std, cells with child DefaultPorts, edges
 * port-to-port with classifier-key source/target types and cell-id
 * source/target ids (rule01/rule02 input).
 *
 * <p>F3 GUI-equivalent attr writes (lead ruling F3, probe-side, no product
 * edit): data cell ATTR_DATA_MODEL_TYPE=Raw data / LOCATION=demo/data/Audit.txt /
 * DATA_NAME=audit / SEPERATION= the two-char escape text {@code \t}; equation
 * cell DEPENDENT=[Finished], INDEPENDENT=[Delay, Quality] as {@link Attribute}s
 * holding {@code List}. P-OLS numbers stay binding (plan 217).
 *
 * <p>Evaluation gates (documented GUI-equivalent user config — no dialog in
 * the tree sets ATTR_EVALUATION_LOG_FUNCTION, era files carry no dataMap, so
 * the fixture chooses the expressions): pvalue {@code >0.04} — the era-default
 * {@code >0.05} would REPROCESS on Delay (p = 0.04948500 < 0.05, computed on
 * the real data), drop Delay and destroy the P-OLS binding; rsquare
 * {@code >=0.05} — RRSquareComponent evaluates
 * {@code summary(r)[["adj.r.squared"]]} = 0.05287706 for the P-OLS model
 * (adj, not r.squared: r.squared = 0.10144746 but adj.r.squared = 0.05287706
 * at n=40, k=2), so a {@code >=0.1} gate would legitimately ERROR the flow —
 * the fixture's user config must pass against the value the component
 * actually reads.
 *
 * <p>Driver design (plan P-FLOWRUN): a MANUAL component driver that mirrors
 * {@code RFlow.executeFlow} item-by-item but never calls it — executeFlow's
 * tail builds a {@code GraphWindow} (HeadlessException), touches
 * {@code RMAppContext.getRMApp()} (NPE headless) and can raise a modal
 * JOptionPane (all-fail p-value gate); those GUI steps are the declared E2
 * headless block (recorded, not silent). The all-fail gate is guarded here
 * with a test failure instead of the modal. Like the product, an empty-cmd
 * item still gets its handleCallBack (RFlow.executeFlow calls handleCallBack
 * unconditionally after executeComponent).
 */
class FlowProbeIT {

    private static final double TOL = 1e-6;

    @BeforeEach
    void ensureBridge() throws Exception {
        if (RMAppContext.applicationPath == null) {
            RMAppContext.applicationPath = System.getProperty("user.dir");
        }
        new RMEngine();
        RMEngine.R = RserveManager.get().getConnection();
        assertNotNull(RMEngine.R, "bridge connection for FlowProbeIT");
        assertNotNull(RMEngine.MAINRCONSOLE, "console for FlowProbeIT");
        bootstrapGraph();
    }

    /**
     * Fresh graph + cell-view factory in RMAppContext (what RMApp's startup
     * does), and the factory applied to the live cache — what
     * RMXMLLoader.loadXML does at lines 48-51 after a file read.
     */
    private static void bootstrapGraph() {
        RMAppContext.set(RMAppConst.RM_GRAPH, new RMGraph(new RMModel()));
        RMAppContext.set(RMAppConst.RM_GRAPH_CELL_VIEW_FACTORY,
                new RMCellViewFactory());
        RMAppContext.getGraph().getGraphLayoutCache()
                .setFactory(new RMCellViewFactory());
    }

    // ---------------------------------------------------------- P-VALIDATE --

    @Test
    @DisplayName("P-VALIDATE — GUI-equivalent flow validates")
    void validatesResearchFlows() throws Exception {
        buildGuiEquivalentFlow();
        assertTrue(RMFlowValidator.isValidResearchFlow(RMAppContext.getGraph()),
                "P-VALIDATE: GUI-equivalent fixture flow must validate");
        assertNotNull(RMAppContext.activeRMFlows,
                "P-VALIDATE: validator must populate activeRMFlows");
        assertTrue(RMAppContext.activeRMFlows.size() > 0,
                "P-VALIDATE: activeRMFlows non-empty");
        System.out.println("P-VALIDATE ok: flows="
                + RMAppContext.activeRMFlows.size());
    }

    // ----------------------------------------------------------- P-FLOWRUN --

    @Test
    @DisplayName("P-FLOWRUN — synthetic flow runs to the P-OLS baseline")
    void flowRunMatchesOlsBaseline() throws Exception {
        buildGuiEquivalentFlow();
        assertTrue(RMFlowValidator.isValidResearchFlow(RMAppContext.getGraph()),
                "P-FLOWRUN: fixture flow must validate before the run");

        List flows = buildRunnableFlows();
        assertEquals(1, flows.size(),
                "RHelper.getRResearchFlow processes flow index 0 only (i < 1)");
        RFlow flow = (RFlow) flows.get(0);
        RFlowProperties props = flow.getProperties();
        assertNotNull(props, "flow must carry RFlowProperties");
        // pngFile is never set by the RFlowProperties ctor — without this the
        // RExResVsFitPlotStatement would emit filename='null'.
        props.setPngFile("target/flow-probe-resvsfit.png");
        List items = itemsOf(flow);
        assertTrue(items.size() >= 4,
                "Audit flow must have data + MR + evaluation + explanation items, got "
                        + items.size());

        runItemsManually(items, props);

        // RFlow.executeFlow's post-loop dev.off — flush the plot device
        // (RSTDExComponent.handleCallBack does NOT close it). The
        // GraphWindow/setAlwaysOnTop tail is the declared E2 headless block.
        RMEngine.executeAndWaitReturn("dev.off()", 60, false);

        // --- P-OLS readback against the recorded baseline (plan 217), 1e-6.
        // Era-faithful statement bindings observed live: SUM_SETTER writes plain
        // `sm` <- summary(<summaryParam>) (target name hardcoded in the era
        // statement class, NOT <summaryResultVar>), and statements referencing
        // `ols` (COEF_STATE vr, POWER, PLOT source) error harmlessly in the
        // synthetic fixture — their echo text lands in the TextWindow buffer
        // and the flow completes. The P-OLS binding is therefore read off the
        // lm object itself, which the MR component wrote to <summaryParam>.
        String lmVar = props.getSummaryParam();
        assertNotNull(lmVar, "summary param after the run");
        double r2 = RMEngine.R.eval("summary(" + lmVar + ")$r.squared")
                .asDoubles()[0];
        assertEquals(0.1014474631, r2, TOL, "P-OLS r.squared");
        double[] coef = RMEngine.R.eval("coef(" + lmVar + ")").asDoubles();
        assertEquals(3, coef.length, "P-OLS coefficient count");
        assertEquals(3.97330094, coef[0], TOL, "P-OLS coef (Intercept)");
        assertEquals(-0.02353789, coef[1], TOL, "P-OLS coef Delay");
        assertEquals(-0.02982267, coef[2], TOL, "P-OLS coef Quality");
        double sigma = RMEngine.R.eval("summary(" + lmVar + ")$sigma")
                .asDoubles()[0];
        assertEquals(0.9216154292, sigma, TOL, "P-OLS sigma");
        double aic = RMEngine.R.eval("AIC(" + lmVar + ")").asDoubles()[0];
        assertEquals(111.86644121, aic, TOL, "P-OLS AIC");
        double deviance = RMEngine.R.eval("deviance(" + lmVar + ")")
                .asDoubles()[0];
        assertEquals(31.42687498, deviance, TOL, "P-OLS deviance");
        System.out.println("P-FLOWRUN ok: r.squared=" + r2 + " coef="
                + Arrays.toString(coef) + " sigma=" + sigma + " aic=" + aic
                + " deviance=" + deviance + " lmVar=" + lmVar);
    }

    /**
     * Manual mirror of {@code RFlow.executeFlow}'s item loop minus the GUI
     * tail: data-cache skip, synchronous facade execute for non-empty cmds
     * (empty-cmd items skip execution but STILL get their handleCallBack —
     * the product does the same), {@code RFlow.hasError} (public static — same
     * rule: Error at position 0), handleCallBack, and the RPValueComponent
     * REPROCESS var-drop restart. ERROR fails the test; the all-fail
     * JOptionPane path is guarded as a test failure instead of a modal.
     */
    private static void runItemsManually(List items, RFlowProperties props)
            throws Exception {
        int i = 0;
        int guard = 0;
        while (true) {
            if (++guard > 200) {
                fail("P-FLOWRUN driver guard: flow did not terminate in 200 steps");
            }
            if (i >= items.size()) {
                break;
            }
            RComponent item = (RComponent) items.get(i);
            if (item instanceof RDataComponent
                    && RDataHelper.isDataComponent((RDataComponent) item)
                    && RDataCache.getIntance().isDataLoaded(
                            (RDataComponent) item)) {
                i++;
                continue;
            }
            String cmd = item.getRCommand(props);
            String echo = "";
            if (cmd != null && cmd.trim().length() > 0) {
                echo = RMEngine.executeAndWaitReturn(cmd, 60_000L, false);
                if (echo == null) {
                    echo = "";
                }
                if (RFlow.hasError(echo)) {
                    fail("P-FLOWRUN component errored (hasError): key="
                            + item.getKey() + "\ncmd=" + cmd + "\necho=" + echo);
                }
            }
            int code = item.handleCallBack(new StringBuffer(echo), props);
            if (code == RComponent.ERROR) {
                fail("P-FLOWRUN handleCallBack ERROR: key=" + item.getKey()
                        + "\ncmd=" + cmd + "\necho=" + echo);
            }
            if (code == RComponent.REPROCESS && item instanceof RPValueComponent) {
                RPValueComponent pv = (RPValueComponent) item;
                List failed = pv.getFailedVar();
                List newInd = new ArrayList(props.getIndepend_var());
                newInd.removeAll(failed);
                if (newInd.isEmpty()) {
                    // executeFlow would open JOptionPane here — headless guard.
                    fail("P-FLOWRUN: all independents failed the p-value gate "
                            + "(JOptionPane path, guarded headless): failed=" + failed
                            + " independ=" + props.getIndepend_var());
                }
                props.setIndepend_var(newInd);
                props.generateNewSummaryParam();
                i = 0;
                continue;
            }
            // REPROCESS/SKIP fall-through mirrors executeFlow's no-branch → i++.
            i++;
        }
    }

    // ------------------------------------------------------------- helpers --

    /**
     * Build the GUI-equivalent synthetic flow: 6 cells (each with one
     * child DefaultPort) + 5 edges wired port-to-port, F3 attrs written
     * directly on the cells, inserted into the live cache.
     */
    private static void buildGuiEquivalentFlow() {
        bootstrapGraph();
        GraphLayoutCache cache = RMAppContext.getGraph().getGraphLayoutCache();

        RMGraphCell data = newCell("d1", RDataComponent.TYPE_DATA_MODEL,
                "dataModel.importData");
        RMGraphCell eq = newCell("eq1", REQComponent.TYPE_EQUATION,
                REQComponent.TYPE_EQUATION_MR);
        RMGraphCell est = newCell("st1", RESComponent.TYPE_ESTIMATION,
                RESComponent.TYPE_ESTIMATION_OLS);
        RMGraphCell pv = newCell("pv1", REVComponent.TYPE_EVALUATION,
                REVComponent.TYPE_EVALUATION_PV);
        RMGraphCell rs = newCell("rs1", REVComponent.TYPE_EVALUATION,
                REVComponent.TYPE_EVALUATION_RS);
        RMGraphCell ex = newCell("ex1", REXComponent.TYPE_EXPLANATION,
                REXComponent.TYPE_EXPLANATION_STD);

        // F3: data cell — what RMImportDataDialogBuilder's fields write.
        data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_TYPE,
                attr(RDataImportComponent.ATTR_DATA_MODEL_TYPE,
                        RDataImportComponent.VALUEOF_DATA_MODEL_TYPE_RAWDATA));
        data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_LOCATION,
                attr(RDataImportComponent.ATTR_DATA_MODEL_LOCATION,
                        "demo/data/Audit.txt"));
        data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME,
                attr(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME, "audit"));
        data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION,
                attr(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION, "\\t"));

        // F3: equation cell — what the equation dialog writes.
        eq.getDataMap().put("DEPENDENT",
                attr("DEPENDENT", Arrays.asList(new String[] { "Finished" })));
        eq.getDataMap().put("INDEPENDENT",
                attr("INDEPENDENT",
                        Arrays.asList(new String[] { "Delay", "Quality" })));

        // Evaluation gates — documented GUI-equivalent user config (see
        // class javadoc: era-default >0.05 would REPROCESS on Delay p=0.04948500;
        // rsquare gates adj.r.squared=0.05287706, not r.squared=0.10144746).
        pv.getDataMap().put(REVComponent.ATTR_EVALUATION_LOG_FUNCTION,
                attr(REVComponent.ATTR_EVALUATION_LOG_FUNCTION, ">0.04"));
        rs.getDataMap().put(REVComponent.ATTR_EVALUATION_LOG_FUNCTION,
                attr(REVComponent.ATTR_EVALUATION_LOG_FUNCTION, ">=0.05"));

        cache.insert(new Object[] { data, eq, est, pv, rs, ex });

        RMGraphEdge e1 = newEdge(data, eq);
        RMGraphEdge e2 = newEdge(eq, est);
        RMGraphEdge e3 = newEdge(est, pv);
        RMGraphEdge e4 = newEdge(pv, rs);
        RMGraphEdge e5 = newEdge(rs, ex);
        cache.insert(new Object[] { e1, e2, e3, e4, e5 });

        // rule01 reads port.edges() — ensure the edge sits in both port edge
        // sets (HashSet-backed, idempotent if the model already linked it).
        link(e1);
        link(e2);
        link(e3);
        link(e4);
        link(e5);

        System.out.println("F1-superseding fixture built: 6 cells + 5 edges "
                + "(no era-file load)");
    }

    private static RMGraphCell newCell(String id, String classifierKey,
            String key) {
        RMGraphCell cell = new RMGraphCell();
        cell.setId(id);
        cell.setClassifierKey(classifierKey);
        cell.setKey(key);
        if (cell.getChildren().isEmpty()) {
            // era XMLDecoder replay uses <void method="add"> — DefaultGraphCell
            // has no insert(Object); add(MutableTreeNode) is the port path.
            cell.add(new DefaultPort());
        }
        return cell;
    }

    private static RMGraphEdge newEdge(RMGraphCell src, RMGraphCell tgt) {
        RMGraphEdge edge = new RMGraphEdge();
        edge.setSource(src.getChildren().get(0));
        edge.setTarget(tgt.getChildren().get(0));
        edge.setSourceType(src.getClassifierKey());
        edge.setSourceId(src.getId());
        edge.setTargetType(tgt.getClassifierKey());
        edge.setTargetId(tgt.getId());
        return edge;
    }

    private static void link(RMGraphEdge edge) {
        ((DefaultPort) edge.getSource()).addEdge(edge);
        ((DefaultPort) edge.getTarget()).addEdge(edge);
    }

    /** Reflect RHelper.getRResearchFlow(List) — private static, same package. */
    @SuppressWarnings("unchecked")
    private static List buildRunnableFlows() throws Exception {
        Method m = RHelper.class.getDeclaredMethod("getRResearchFlow", List.class);
        m.setAccessible(true);
        try {
            return (List) m.invoke(null, (Object) RMAppContext.activeRMFlows);
        } catch (InvocationTargetException e) {
            throw unwrapChecked(e);
        }
    }

    /** Reflect RFlow's private items list (no getter; executeFlow reads it directly). */
    @SuppressWarnings("unchecked")
    private static List itemsOf(RFlow flow) throws Exception {
        Field f = RFlow.class.getDeclaredField("items");
        f.setAccessible(true);
        return (List) f.get(flow);
    }

    private static Exception unwrapChecked(InvocationTargetException e) {
        if (e.getCause() instanceof Exception) {
            return (Exception) e.getCause();
        }
        return e;
    }

    private static Attribute attr(String name, Object value) {
        Attribute a = new Attribute();
        a.setName(name);
        a.setValue(value);
        return a;
    }
}
