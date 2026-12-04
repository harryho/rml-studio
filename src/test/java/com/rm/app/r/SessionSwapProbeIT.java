package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;

import org.jgraph.event.GraphLayoutCacheEvent;
import org.jgraph.event.GraphLayoutCacheListener;
import org.jgraph.event.GraphModelEvent;
import org.jgraph.event.GraphModelListener;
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
import com.rm.app.r.component.explanation.REXComponent;
import com.rm.app.r.flow.RFlow;
import com.rm.app.ui.RMAppDiagramPane;
import com.rm.app.ui.action.ActionHelper;
import com.rm.app.validate.RMFlowValidator;

/**
 * The session capability: a run owns its canvas snapshot, the canvas is free
 * to change under it, the re-attached snapshot is live (undo fires), the
 * cache refuses to re-point while the run holds the engine, ▶ records a
 * queued entry instead of failing silently, and stop is truthful — the flag
 * survives the stop call until the worker has left the engine, and a flow
 * that errors mid-chain leaves no open graphics device behind.
 *
 * <p>The runs here are the real audit OLS chain through the real worker
 * ({@code RHelper.runResearchFlow}), seconds long; the probe's swap steps
 * land well inside that window.
 */
class SessionSwapProbeIT {

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for SessionSwapProbeIT");
		assertNotNull(RMEngine.MAINRCONSOLE, "console for SessionSwapProbeIT");
	}

	@Test
	@DisplayName("P-SESSION-SWAP — the canvas swaps under a live run and returns alive")
	void sessionSwapTruthfulStopAndDeviceHygiene() throws Exception {
		// -- the running session: the audit OLS fixture, validated, started
		RMGraph graphA = bootstrapGraph();
		buildAuditOlsFlow(graphA);
		assertTrue(RMFlowValidator.isValidResearchFlow(graphA), "flow A must validate");
		RMAppDiagramPane pane = new RMAppDiagramPane(graphA);
		RMAppContext.set(RMAppConst.RM_RESEARCH_FLOW_PANE, pane);

		List<String> before = capture(graphA);
		assertFalse(before.isEmpty(), "flow A must have cells before the run");

		RHelper.runResearchFlow(RMAppContext.activeRMFlows);
		RunSession sessionA = waitRunning(30_000);
		assertNotNull(sessionA, "a session must be running after start");

		// -- open another flow while the session runs: the canvas swaps
		GraphLayoutCache cacheB = buildFlowBCache();
		RHelper.attachCanvasCache(cacheB);
		assertTrue(cellIds(graphA).contains("b1"), "flow B's cell must be on the canvas");
		assertFalse(cellIds(graphA).contains("d1"), "flow A's cells must be off the canvas");

		// -- the cache must not be re-pointed while the run owns the engine
		assertEquals(RDataCache.PROCESS_REFUSED_RUN_ACTIVE,
				(Integer) RDataCache.getIntance().initial(false),
				"the cache must refuse re-pointing while a run is active");

		// -- ▶ during a run records a queued entry (no silent swallow)
		graphA.setReferXML("demo/flows/other-flow.rmls");
		ActionHelper.applyRunDecision(ActionHelper.RUN_QUEUE);
		assertTrue(hasQueuedSession(), "the queued decision must record a session");

		// -- re-pick: the snapshot comes back alive
		RHelper.showSession(sessionA);
		List<String> after = capture(graphA);
		assertEquals(before, after,
				"the re-attached snapshot must restore the exact cells and positions");

		// -- the returned canvas is live: an edit fires undoable edits, and
		// the pane's undo manager received them through the re-bound model
		final int[] undoCount = new int[1];
		javax.swing.event.UndoableEditListener counter =
				new javax.swing.event.UndoableEditListener() {
					public void undoableEditHappened(javax.swing.event.UndoableEditEvent e) {
						undoCount[0]++;
					}
				};
		graphA.getModel().addUndoableEditListener(counter);
		insertTrailingCell(graphA);
		assertTrue(undoCount[0] > 0,
				"an edit after the swap must reach a listener registered on the re-attached model");
		assertTrue(pane.getGraphUndoManager().canUndo(),
				"the pane's undo manager must be live on the re-attached model");

		// -- stop is truthful: the flag survives the stop call
		RHelper.stopReasearchFlow();
		assertTrue(RHelper.isRunning,
				"isRunning must still be true immediately after the stop call — "
						+ "the run has not left the engine yet");
		waitNotRunning(120_000);
		assertFalse(RHelper.isRunning, "isRunning must clear only after the worker exits");
		assertEquals(RunSession.State.STOPPED, sessionA.state,
				"the stopped session's state must say stopped");

		// -- device hygiene: an open device does not survive a failed flow
		RMEngine.execute("png(filename='" + RMAppContext.cachePath.replace('\\', '/')
				+ "session-probe-dev.png', width=100, height=100)", false);
		RMGraph graphErr = bootstrapGraph();
		buildErroringFlow(graphErr);
		assertTrue(RMFlowValidator.isValidResearchFlow(graphErr), "the error flow must validate");
		RHelper.runResearchFlow(RMAppContext.activeRMFlows);
		RunSession sessionErr = waitRunning(30_000);
		assertNotNull(sessionErr);
		waitSessionDone(sessionErr, 120_000);
		String dev = RMEngine.executeAndWaitReturn("as.character(dev.cur())", 30_000, false);
		// the echo carries R's printed form: `[1] "1"` — 1 is the null device
		assertTrue(dev != null && dev.contains("\"1\""),
				"a failed flow must leave no open graphics device — dev.cur() said: " + dev);
		assertEquals(RunSession.State.FAILED, sessionErr.state,
				"the erroring session must be marked failed");

		// -- the replayed OLS baseline: the erroring chain trains the OLS
		// model BEFORE its rsquare gate errors, so the recorded FlowProbeIT
		// constants must hold for the run the session machinery drove
		String lmVar = sessionErr.flow.getProperties().getSummaryParam();
		double r2 = RMEngine.R.eval("summary(" + lmVar + ")$r.squared").asDoubles()[0];
		assertEquals(0.1014474631, r2, 1e-6, "the replayed OLS baseline r.squared");
	}

	// ------------------------------------------------------------- fixtures --

	/** Fresh graph + factory in RMAppContext; returns the new graph. */
	private RMGraph bootstrapGraph() {
		RMGraph graph = new RMGraph(new RMModel());
		RMAppContext.set(RMAppConst.RM_GRAPH, graph);
		RMAppContext.set(RMAppConst.RM_GRAPH_CELL_VIEW_FACTORY, new RMCellViewFactory());
		graph.getGraphLayoutCache().setFactory(new RMCellViewFactory());
		return graph;
	}

	/** The audit OLS chain, the FlowProbeIT fixture, on the given graph. */
	private void buildAuditOlsFlow(RMGraph graph) {
		GraphLayoutCache cache = graph.getGraphLayoutCache();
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
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_TYPE,
				attr(RDataImportComponent.ATTR_DATA_MODEL_TYPE,
						RDataImportComponent.VALUEOF_DATA_MODEL_TYPE_RAWDATA));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_LOCATION,
				attr(RDataImportComponent.ATTR_DATA_MODEL_LOCATION, "demo/data/Audit.txt"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME,
				attr(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME, "audit"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION,
				attr(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION, "\\t"));
		eq.getDataMap().put("DEPENDENT",
				attr("DEPENDENT", Arrays.asList(new String[] { "Finished" })));
		eq.getDataMap().put("INDEPENDENT",
				attr("INDEPENDENT", Arrays.asList(new String[] { "Delay", "Quality" })));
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
		// rule01 reads port.edges() — the edge sits in both port edge sets
		link(e1);
		link(e2);
		link(e3);
		link(e4);
		link(e5);
	}

	/** The same chain but the rsquare gate demands more than the value can pass. */
	private void buildErroringFlow(RMGraph graph) {
		buildAuditOlsFlow(graph);
		for (RMGraphCell cell : cellsOf(graph)) {
			if ("rs1".equals(cell.getId())) {
				// the recorded adj.r.squared is 0.05287706 — this gate
				// legitimately ERRORs the flow mid-chain (evaluation row)
				cell.getDataMap().put(REVComponent.ATTR_EVALUATION_LOG_FUNCTION,
						attr(REVComponent.ATTR_EVALUATION_LOG_FUNCTION, ">=5"));
			}
		}
	}

	/** A one-cell cache with its own model — the "other flow" being opened. */
	private GraphLayoutCache buildFlowBCache() {
		RMModel model = new RMModel();
		RMCellViewFactory factory = new RMCellViewFactory();
		GraphLayoutCache cache = new GraphLayoutCache(model, factory, true);
		RMGraphCell b = newCell("b1", RDataComponent.TYPE_DATA_MODEL,
				"dataModel.importData");
		cache.insert(new Object[] { b });
		return cache;
	}

	// ------------------------------------------------------------ mechanics --

	private void insertTrailingCell(RMGraph graph) {
		RMGraphCell extra = newCell("zz-extra", RDataComponent.TYPE_DATA_MODEL,
				"dataModel.importData");
		graph.getGraphLayoutCache().insert(new Object[] { extra });
	}

	private List<String> capture(RMGraph graph) {
		java.util.List<String> out = new java.util.ArrayList<String>();
		for (RMGraphCell c : cellsOf(graph)) {
			out.add(c.getId() + "|" + c.getPosX() + "|" + c.getPosY());
		}
		java.util.Collections.sort(out);
		return out;
	}

	private java.util.List<String> cellIds(RMGraph graph) {
		java.util.List<String> ids = new java.util.ArrayList<String>();
		for (RMGraphCell c : cellsOf(graph)) {
			ids.add(c.getId());
		}
		return ids;
	}

	@SuppressWarnings("unchecked")
	private java.util.List<RMGraphCell> cellsOf(RMGraph graph) {
		java.util.List<RMGraphCell> out = new java.util.ArrayList<RMGraphCell>();
		for (Object v : graph.getGraphLayoutCache().getCellViews()) {
			if (v instanceof org.jgraph.graph.VertexView) {
				Object cell = ((org.jgraph.graph.VertexView) v).getCell();
				if (cell instanceof RMGraphCell) {
					out.add((RMGraphCell) cell);
				}
			}
		}
		return out;
	}

	private RMGraphCell newCell(String id, String classifierKey, String key) {
		RMGraphCell cell = new RMGraphCell();
		cell.setId(id);
		cell.setClassifierKey(classifierKey);
		cell.setKey(key);
		if (cell.getChildren().isEmpty()) {
			cell.add(new DefaultPort());
		}
		return cell;
	}

	private RMGraphEdge newEdge(RMGraphCell src, RMGraphCell tgt) {
		RMGraphEdge edge = new RMGraphEdge();
		edge.setSource(src.getChildren().get(0));
		edge.setTarget(tgt.getChildren().get(0));
		edge.setSourceType(src.getClassifierKey());
		edge.setSourceId(src.getId());
		edge.setTargetType(tgt.getClassifierKey());
		edge.setTargetId(tgt.getId());
		return edge;
	}

	private void link(RMGraphEdge edge) {
		((DefaultPort) edge.getSource()).addEdge(edge);
		((DefaultPort) edge.getTarget()).addEdge(edge);
	}

	private Attribute attr(String name, Object value) {
		Attribute a = new Attribute();
		a.setName(name);
		a.setValue(value);
		return a;
	}

	private RunSession waitRunning(long timeoutMs) throws InterruptedException {
		long deadline = System.currentTimeMillis() + timeoutMs;
		while (System.currentTimeMillis() < deadline) {
			RunSession s = RHelper.activeSession();
			if (s != null) {
				return s;
			}
			Thread.sleep(100);
		}
		return null;
	}

	private void waitNotRunning(long timeoutMs) throws InterruptedException {
		long deadline = System.currentTimeMillis() + timeoutMs;
		while (System.currentTimeMillis() < deadline && RHelper.isRunning) {
			Thread.sleep(100);
		}
	}

	private void waitSessionDone(RunSession session, long timeoutMs) throws InterruptedException {
		long deadline = System.currentTimeMillis() + timeoutMs;
		while (System.currentTimeMillis() < deadline && !session.isFinished()) {
			Thread.sleep(100);
		}
	}

	private boolean hasQueuedSession() {
		for (RunSession s : RHelper.sessions()) {
			if (s.state == RunSession.State.QUEUED) {
				return true;
			}
		}
		return false;
	}
}
