package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.geom.Point2D;
import java.beans.XMLDecoder;
import java.io.BufferedInputStream;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;

import org.jgraph.graph.DefaultGraphCell;
import org.jgraph.graph.DefaultPort;
import org.jgraph.graph.GraphConstants;
import org.jgraph.graph.GraphLayoutCache;
import org.junit.jupiter.api.Test;

import com.rm.app.RMAppConst;
import com.rm.app.RMAppContext;
import com.rm.app.RMResources;
import com.rm.app.graph.Attribute;
import com.rm.app.graph.RMCellViewFactory;
import com.rm.app.graph.RMGraph;
import com.rm.app.graph.RMGraphCell;
import com.rm.app.graph.RMGraphEdge;
import com.rm.app.graph.RMGraphFactory;
import com.rm.app.graph.RMModel;
import com.rm.app.r.component.evaluation.RAccuracyComponent;
import com.rm.app.r.component.explanation.REXComponent;
import com.rm.app.r.component.model.RModelComponent;

/**
 * One-off authoring harness (no ProbeIT segment, so the failsafe includes
 * never pick it up; run explicitly with
 * {@code -Dit.test=AddFlowExplanationIT}).
 *
 * Adds the explanation row to the demo flow: the committed file is decoded,
 * every cell is rebuilt through the product's palette-drag factory (so the
 * cells keep their era-shape visuals), the model explanation cell is created
 * with its four attributes and wired after the confusion matrix, and the
 * result is saved over the demo file with the product saver.
 */
public class AddFlowExplanationIT {

	private static final String FLOW = "demo/flows/nnet-iris.rmls";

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

	@Test
	void addsTheExplanationRow() throws Exception {
		requireRewriteConsent();
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		RMResources.addBundle("com.rm.config.rmcomponent");

		XMLDecoder d = new XMLDecoder(new BufferedInputStream(
				new FileInputStream(FLOW)));
		GraphLayoutCache oldCache = (GraphLayoutCache) d.readObject();
		d.close();

		List<RMGraphCell> oldCells = new ArrayList<RMGraphCell>();
		List<RMGraphEdge> oldEdges = new ArrayList<RMGraphEdge>();
		for (Object o : oldCache.getVisibleSet()) {
			if (o instanceof RMGraphCell) {
				oldCells.add((RMGraphCell) o);
			} else if (o instanceof RMGraphEdge) {
				oldEdges.add((RMGraphEdge) o);
			}
		}
		assertEquals(6, oldCells.size(), "the committed flow carries six cells");

		RMGraphFactory factory = new RMGraphFactory();
		RMModel model = new RMModel();
		// partial mode with BOUNDS local attributes — the wiring the product
		// uses; without it jgraph keeps no visibleSet and the saver writes
		// cell-less XML.
		GraphLayoutCache cache = new GraphLayoutCache(model,
				new RMCellViewFactory(), true);
		RMGraph graph = new RMGraph(model);
		graph.setGraphLayoutCache(cache);

		List<DefaultGraphCell> fresh = new ArrayList<DefaultGraphCell>();
		for (RMGraphCell old : oldCells) {
			fresh.add(rebuild(factory, old));
		}

		// the explanation row, wired after the confusion matrix
		RMGraphCell explanation = factory.createCell(
				new Point2D.Double(1240, 140),
				RMResources.getString(REXComponent.TYPE_EXPLANATION_MODEL
						+ RMResources.SUFFIX_LABEL),
				RMResources.getString(REXComponent.TYPE_EXPLANATION_MODEL
						+ RMResources.SUFFIX_ICON), 30, 30);
		explanation.setId("ex1");
		explanation.setKey(REXComponent.TYPE_EXPLANATION_MODEL);
		explanation.setClassifierKey(REXComponent.TYPE_EXPLANATION);
		explanation.setName("Model Explanation");
		explanation.setViewLabel(RMResources.getString(
				REXComponent.TYPE_EXPLANATION_MODEL + RMResources.SUFFIX_VIEWLABEL));
		explanation.setPosX(Double.valueOf(1240));
		explanation.setPosY(Double.valueOf(140));
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_PRED,
				attr(RAccuracyComponent.ATTR_EVAL_PRED, "pred_class"));
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_DATA,
				attr(RAccuracyComponent.ATTR_EVAL_REF_DATA, "test"));
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_VAR,
				attr(RAccuracyComponent.ATTR_EVAL_REF_VAR, "Species"));
		explanation.getDataMap().put(RModelComponent.ATTR_MODEL_VAR,
				attr(RModelComponent.ATTR_MODEL_VAR, "nn_model"));
		explanation.setAllowsChildren(true);
		explanation.add(new DefaultPort());
		fresh.add(explanation);

		for (RMGraphEdge oe : oldEdges) {
			fresh.add(edge(cellById(oldCells, fresh, oe.getSourceId()),
					cellById(oldCells, fresh, oe.getTargetId()), oe.getSourceId(),
					oe.getTargetId()));
		}
		RMGraphCell confusion = cellById(oldCells, fresh, "cf1");
		fresh.add(edge(confusion, explanation, "cf1", "ex1"));

		RMAppContext.set(RMAppConst.RM_GRAPH, graph);
		cache.insert(fresh.toArray());

		com.rm.app.io.RMXMLSaver.saveToXML(
				new java.io.File(FLOW).getAbsolutePath());

		// verify: re-decode and assert the row is there with its attributes
		XMLDecoder v = new XMLDecoder(new BufferedInputStream(
				new FileInputStream(FLOW)));
		GraphLayoutCache check = (GraphLayoutCache) v.readObject();
		v.close();
		int cells = 0;
		boolean found = false;
		for (Object o : check.getVisibleSet()) {
			if (o instanceof RMGraphCell) {
				cells++;
				RMGraphCell c = (RMGraphCell) o;
				if (REXComponent.TYPE_EXPLANATION_MODEL.equals(c.getKey())) {
					found = true;
					assertNotNull(c.getViewLabel(), "the explanation cell has a view label");
					assertTrue(GraphConstants.getIcon(c.getAttributes()) != null,
							"the explanation cell carries its icon");
					assertEquals("pred_class",
							c.getDataMap().get(RAccuracyComponent.ATTR_EVAL_PRED)
									.getValue(), "the prediction vector attribute");
					assertEquals("nn_model",
							c.getDataMap().get(RModelComponent.ATTR_MODEL_VAR)
									.getValue(), "the model variable attribute");
				}
			}
		}
		assertEquals(7, cells, "the flow now carries seven cells");
		assertTrue(found, "the explanation row must be in the saved flow");
		System.out.println("AddFlowExplanationIT ok: seven cells, explanation row saved");
	}

	private static RMGraphCell rebuild(RMGraphFactory factory, RMGraphCell old) {
		String key = old.getKey();
		RMGraphCell cell = factory.createCell(
				new Point2D.Double(old.getPosX() == null ? 0 : old.getPosX(),
						old.getPosY() == null ? 0 : old.getPosY()),
				RMResources.getString(key + RMResources.SUFFIX_LABEL),
				RMResources.getString(key + RMResources.SUFFIX_ICON), 30, 30);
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
		return cell;
	}

	private static RMGraphCell cellById(List<RMGraphCell> oldCells,
			List<DefaultGraphCell> fresh, String id) {
		for (int i = 0; i < oldCells.size(); i++) {
			if (id.equals(oldCells.get(i).getId())) {
				return (RMGraphCell) fresh.get(i);
			}
		}
		throw new IllegalStateException("no cell with id " + id);
	}

	private static RMGraphEdge edge(RMGraphCell src, RMGraphCell tgt,
			String sourceId, String targetId) {
		RMGraphEdge e = new RMGraphEdge();
		e.setSource(src.getChildren().get(0));
		e.setTarget(tgt.getChildren().get(0));
		e.setSourceType(src.getClassifierKey());
		e.setSourceId(sourceId);
		e.setTargetType(tgt.getClassifierKey());
		e.setTargetId(targetId);
		((DefaultPort) e.getSource()).addEdge(e);
		((DefaultPort) e.getTarget()).addEdge(e);
		return e;
	}

	private static Attribute attr(String name, Object value) {
		Attribute a = new Attribute();
		a.setName(name);
		a.setValue(value);
		return a;
	}
}
