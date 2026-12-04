package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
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
import com.rm.app.r.component.data.RDataComponent;
import com.rm.app.r.component.data.RDataImportComponent;
import com.rm.app.r.component.equation.REQComponent;
import com.rm.app.r.component.estimation.RESComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.explanation.REXComponent;
import com.rm.app.ui.action.ActionHelper;
import com.rm.app.validate.RMFlowValidator;

/**
 * The queue executor: a flow queued while another runs starts automatically
 * when the running session ends - off-screen. The visible canvas is never
 * replaced by a queued start (the scratch graph is not the application's
 * graph), the queued session runs to its recorded outcome, and its snapshot
 * is re-pickable from the runs list.
 */
class QueuedStartProbeIT {

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for QueuedStartProbeIT");
		assertNotNull(RMEngine.MAINRCONSOLE, "console for QueuedStartProbeIT");
	}

	@Test
	@DisplayName("P-QUEUED-START — the queued flow starts when the running session ends")
	void queuedFlowStartsWhenRunningSessionEnds() throws Exception {
		// -- the visible canvas: the audit OLS flow, running as session A
		RMGraph graph = bootstrapGraph();
		buildAuditOlsFlow(graph);
		assertTrue(RMFlowValidator.isValidResearchFlow(graph), "flow A must validate");
		RMGraph visibleGraphBefore = RMAppContext.getGraph();

		RHelper.runResearchFlow(RMAppContext.activeRMFlows);
		RunSession sessionA = waitRunning(30_000);
		assertNotNull(sessionA, "a session must be running after start");

		// -- queue a REAL demo flow while A runs
		File queuedFile = new File("demo/flows/nnet-iris.rmls");
		assertTrue(queuedFile.isFile(), "the queued demo flow must exist");
		graph.setReferXML(queuedFile.getAbsolutePath());
		ActionHelper.applyRunDecision(ActionHelper.RUN_QUEUE);
		RunSession queued = waitQueued(10_000);
		assertNotNull(queued, "the queue decision must record a queued session");

		// -- A completes; the queued flow must start off-screen
		waitSessionDone(sessionA, 120_000);
		RunSession started = waitQueuedStarted(queued, 60_000);
		assertNotNull(started, "the queued session must start when A ends");
		assertSame(RMAppContext.getGraph(), visibleGraphBefore,
				"a queued start must never replace the visible canvas");
		assertEquals(RunSession.State.RUNNING, started.state, "the queued session runs");

		// -- the queued run completes on its own
		waitSessionDone(started, 180_000);
		assertEquals(RunSession.State.DONE, started.state,
				"the queued flow must run end-to-end — outcome: " + started.outcome);
	}

	// ------------------------------------------------------------- fixtures --

	private RMGraph bootstrapGraph() {
		RMGraph graph = new RMGraph(new RMModel());
		RMAppContext.set(RMAppConst.RM_GRAPH, graph);
		RMAppContext.set(RMAppConst.RM_GRAPH_CELL_VIEW_FACTORY,
				new RMCellViewFactory());
		graph.getGraphLayoutCache().setFactory(new RMCellViewFactory());
		return graph;
	}

	private void buildAuditOlsFlow(RMGraph graph) {
		GraphLayoutCacheFixture.build(graph, "d1", "eq1", "st1", "pv1", "rs1", "ex1");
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

	private RunSession waitQueued(long timeoutMs) throws InterruptedException {
		long deadline = System.currentTimeMillis() + timeoutMs;
		while (System.currentTimeMillis() < deadline) {
			for (RunSession s : RHelper.sessions()) {
				if (s.state == RunSession.State.QUEUED) {
					return s;
				}
			}
			Thread.sleep(100);
		}
		return null;
	}

	private RunSession waitQueuedStarted(RunSession queued, long timeoutMs)
			throws InterruptedException {
		long deadline = System.currentTimeMillis() + timeoutMs;
		while (System.currentTimeMillis() < deadline) {
			if (queued.state == RunSession.State.RUNNING) {
				return queued;
			}
			if (queued.isFinished()) {
				fail("the queued session finished without running: " + queued.outcome);
			}
			Thread.sleep(100);
		}
		fail("the queued session never started within " + timeoutMs + " ms");
		return null;
	}

	private void waitSessionDone(RunSession session, long timeoutMs)
			throws InterruptedException {
		long deadline = System.currentTimeMillis() + timeoutMs;
		while (System.currentTimeMillis() < deadline && !session.isFinished()) {
			Thread.sleep(100);
		}
		assertTrue(session.isFinished(), "the session must finish within the window");
	}

	private static void fail(String message) {
		throw new AssertionError(message);
	}

	private void assertSame(Object expected, Object actual, String message) {
		assertTrue(expected == actual, message);
	}

	// the audit OLS fixture (the FlowProbeIT pattern), local to this probe
	private static final class GraphLayoutCacheFixture {
		static void build(RMGraph graph, String dId, String eqId, String stId,
				String pvId, String rsId, String exId) {
			org.jgraph.graph.GraphLayoutCache cache = graph.getGraphLayoutCache();
			RMGraphCell data = newCell(dId, RDataComponent.TYPE_DATA_MODEL,
					"dataModel.importData");
			RMGraphCell eq = newCell(eqId, REQComponent.TYPE_EQUATION,
					REQComponent.TYPE_EQUATION_MR);
			RMGraphCell est = newCell(stId, RESComponent.TYPE_ESTIMATION,
					RESComponent.TYPE_ESTIMATION_OLS);
			RMGraphCell pv = newCell(pvId, REVComponent.TYPE_EVALUATION,
					REVComponent.TYPE_EVALUATION_PV);
			RMGraphCell rs = newCell(rsId, REVComponent.TYPE_EVALUATION,
					REVComponent.TYPE_EVALUATION_RS);
			RMGraphCell ex = newCell(exId, REXComponent.TYPE_EXPLANATION,
					REXComponent.TYPE_EXPLANATION_STD);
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
			link(e1);
			link(e2);
			link(e3);
			link(e4);
			link(e5);
		}

		private static RMGraphCell newCell(String id, String classifierKey, String key) {
			RMGraphCell cell = new RMGraphCell();
			cell.setId(id);
			cell.setClassifierKey(classifierKey);
			cell.setKey(key);
			if (cell.getChildren().isEmpty()) {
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

		private static Attribute attr(String name, Object value) {
			Attribute a = new Attribute();
			a.setName(name);
			a.setValue(value);
			return a;
		}
	}
}
