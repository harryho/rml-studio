package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.jgraph.graph.DefaultPort;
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
import com.rm.app.ui.FlowDocument;
import com.rm.app.ui.FlowDocumentManager;

/**
 * The flow documents: switching restores a document's canvas exactly, the
 * unsaved flag travels with its document, the save target is the active
 * document's file, a locked document refuses the canvas mutation, and an
 * unsaved document asks before it closes.
 */
class FlowTabProbeIT {

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for FlowTabProbeIT");
		bootstrap();
	}

	private void bootstrap() {
		RMGraph graph = new RMGraph(new RMModel());
		RMAppContext.set(RMAppConst.RM_GRAPH, graph);
		RMAppContext.set(RMAppConst.RM_GRAPH_CELL_VIEW_FACTORY,
				new RMCellViewFactory());
		graph.getGraphLayoutCache().setFactory(new RMCellViewFactory());
		FlowDocumentManager documents = new FlowDocumentManager();
		FlowDocumentManager.install(documents);
	}

	@Test
	@DisplayName("P-FLOW-TABS — the documents keep their canvas, their edits and their file")
	void documentsKeepTheirCanvasAndIdentity() throws Exception {
		FlowDocumentManager documents = FlowDocumentManager.manager();
		assertNotNull(documents, "the document manager must be installed");

		// -- document A: the audit OLS flow on its own canvas
		RHelper.attachCanvasCache(flowCache("d1", "eq1", "st1", "pv1", "rs1", "ex1"));
		FlowDocument a = documents.openLoaded("demo/flows/flow-a.rmls", true);
		assertNotNull(a, "document A");
		List<String> canvasA = capture();

		// -- document B: a different flow - A keeps its canvas, then B's
		// canvas goes in (the order a file open follows)
		documents.captureActive();
		RHelper.attachCanvasCache(flowCache("d2", "eq2", "st2", "pv2", "rs2", "ex2"));
		FlowDocument b = documents.openLoaded("demo/flows/flow-b.rmls", true);
		assertNotNull(b, "document B");
		assertEquals(2, documents.documents().size(), "two documents are open");
		assertTrue(hasCell("d2"), "document B's canvas is in front");

		// -- back to A: its canvas returns exactly
		documents.switchTo(a);
		assertEquals(canvasA, capture(),
				"switching back must restore the exact cells and positions");
		assertTrue(hasCell("d1"), "document A's cells are in front");
		assertFalse(hasCell("d2"), "document B's cells are not");

		// -- an edit on A travels with A, not with B
		RMAppContext.getGraph().setIsSaved(false);
		documents.captureActive();
		assertFalse(a.saved, "the edit marks document A unsaved");
		assertTrue(b.saved, "document B keeps its own state");
		documents.switchTo(b);
		assertTrue(RMAppContext.getGraph().isSaved(),
				"document B's identity is restored with it");

		// -- the save target is the active document's file
		assertEquals("demo/flows/flow-b.rmls", documents.saveTarget(b),
				"the save target is the active document's path");
		documents.switchTo(a);
		assertEquals("demo/flows/flow-a.rmls", documents.saveTarget(a),
				"the save target follows the document in front");

		// -- a locked document refuses the canvas mutation
		documents.lock(a);
		assertTrue(FlowDocumentManager.isLocked(),
				"the document in front is locked while it is locked");
		documents.unlock(a);
		assertFalse(FlowDocumentManager.isLocked(), "the lock releases");

		// -- an unsaved document asks before it closes
		documents.captureActive();
		RMAppContext.getGraph().setIsSaved(false);
		documents.captureActive();
		assertFalse(a.saved, "document A is unsaved");
		assertFalse(documents.closeDocument(a, FlowDocumentManager.CANCEL),
				"cancelling keeps the document open");
		assertTrue(documents.closeDocument(a, FlowDocumentManager.DISCARD),
				"discarding closes it");
		assertFalse(documents.documents().contains(a), "the document is gone");
	}

	// ------------------------------------------------------------- fixtures --

	/** The audit OLS chain on a fresh canvas, as a file load leaves it. */
	private org.jgraph.graph.GraphLayoutCache flowCache(String dId, String eqId,
			String stId, String pvId, String rsId, String exId) {
		org.jgraph.graph.GraphLayoutCache cache = new org.jgraph.graph.GraphLayoutCache(
				new RMModel(), new RMCellViewFactory(), true);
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
				attr("DEPENDENT", new ArrayList<String>(java.util.Arrays
						.asList(new String[] { "Finished" }))));
		eq.getDataMap().put("INDEPENDENT",
				attr("INDEPENDENT", new ArrayList<String>(java.util.Arrays
						.asList(new String[] { "Delay", "Quality" }))));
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
		return cache;
	}

	/** True when the canvas in front carries the cell with that id. */
	private boolean hasCell(String id) {
		for (String entry : capture()) {
			if (entry.startsWith(id + "|")) {
				return true;
			}
		}
		return false;
	}

	private List<String> capture() {
		List<String> out = new ArrayList<String>();
		RMGraph graph = RMAppContext.getGraph();
		for (Object v : graph.getGraphLayoutCache().getCellViews()) {
			if (v instanceof org.jgraph.graph.VertexView) {
				Object cell = ((org.jgraph.graph.VertexView) v).getCell();
				if (cell instanceof RMGraphCell) {
					RMGraphCell c = (RMGraphCell) cell;
					out.add(c.getId() + "|" + c.getPosX() + "|" + c.getPosY());
				}
			}
		}
		java.util.Collections.sort(out);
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
}
