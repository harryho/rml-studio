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
import com.rm.app.r.component.data.RDataComponent;
import com.rm.app.r.component.data.RDataImportComponent;
import com.rm.app.r.component.evaluation.RAccuracyComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.explanation.REXComponent;
import com.rm.app.r.component.model.RMLR3Component;
import com.rm.app.r.component.model.RModelComponent;

/**
 * One-off authoring harness (no ProbeIT segment, so the failsafe includes
 * never pick it up; run explicitly with
 * {@code -Dit.test=AddMlr3DemoFlowIT -Drmls.flow.rewrite=true}).
 *
 * Writes the mlr3 demo flow: the cells are created through the product's
 * palette-drag factory — so they carry the era-shape visuals — wired into
 * the four-cell chain, and saved with the product saver.
 */
public class AddMlr3DemoFlowIT {

	private static final String FLOW = "demo/flows/mlr3-iris.rmls";

	/**
	 * This harness writes a tracked demo file, so it only runs when the
	 * caller asks for it explicitly: {@code -Drmls.flow.rewrite=true}.
	 */
	private static void requireWriteConsent() {
		if (!"true".equalsIgnoreCase(System.getProperty("rmls.flow.rewrite"))) {
			throw new IllegalStateException(
					"this harness writes " + FLOW + " - run it with -Drmls.flow.rewrite=true");
		}
	}

	@Test
	void writesTheMlr3DemoFlow() throws Exception {
		requireWriteConsent();
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		RMResources.addBundle("com.rm.config.rmcomponent");

		RMGraphFactory factory = new RMGraphFactory();
		RMModel model = new RMModel();
		// partial mode with BOUNDS local attributes — the wiring the product
		// uses; without it jgraph keeps no visibleSet and the saver writes
		// cell-less XML
		GraphLayoutCache cache = new GraphLayoutCache(model,
				new RMCellViewFactory(), true);
		RMGraph graph = new RMGraph(model);
		graph.setGraphLayoutCache(cache);

		RMGraphCell data = cell(factory, "d1", RDataComponent.TYPE_DATA_MODEL,
				RDataComponent.TYPE_DATA_MODEL_IMP, 40, 140);
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_TYPE,
				attr(RDataImportComponent.ATTR_DATA_MODEL_TYPE,
						RDataImportComponent.VALUEOF_DATA_MODEL_TYPE_RAWDATA));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_LOCATION,
				attr(RDataImportComponent.ATTR_DATA_MODEL_LOCATION,
						"demo/data/iris.csv"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME,
				attr(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME, "iris"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION,
				attr(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION, ","));

		RMGraphCell mlr3 = cell(factory, "m1", RModelComponent.TYPE_MODEL,
				RModelComponent.TYPE_MODEL_MLR3, 340, 140);
		mlr3.getDataMap().put(RMLR3Component.ATTR_MLR3_DATA,
				attr(RMLR3Component.ATTR_MLR3_DATA, "iris"));
		mlr3.getDataMap().put(RMLR3Component.ATTR_MLR3_TARGET,
				attr(RMLR3Component.ATTR_MLR3_TARGET, "Species"));
		mlr3.getDataMap().put(RMLR3Component.ATTR_MLR3_TASK_ID,
				attr(RMLR3Component.ATTR_MLR3_TASK_ID, "iris"));
		mlr3.getDataMap().put(RMLR3Component.ATTR_MLR3_LEARNER,
				attr(RMLR3Component.ATTR_MLR3_LEARNER, "classif.svm"));
		mlr3.getDataMap().put(RMLR3Component.ATTR_MLR3_MEASURE,
				attr(RMLR3Component.ATTR_MLR3_MEASURE, "classif.acc"));
		mlr3.getDataMap().put(RMLR3Component.ATTR_MLR3_PREDICTION,
				attr(RMLR3Component.ATTR_MLR3_PREDICTION, "mlr3_pred"));
		mlr3.getDataMap().put(RMLR3Component.ATTR_MLR3_PLOT_X,
				attr(RMLR3Component.ATTR_MLR3_PLOT_X, "Sepal.Length"));
		mlr3.getDataMap().put(RMLR3Component.ATTR_MLR3_PLOT_Y,
				attr(RMLR3Component.ATTR_MLR3_PLOT_Y, "Sepal.Width"));
		mlr3.getDataMap().put(RMLR3Component.ATTR_MLR3_PLOT_RESOLUTION,
				attr(RMLR3Component.ATTR_MLR3_PLOT_RESOLUTION, "100"));

		RMGraphCell accuracy = cell(factory, "ac1", REVComponent.TYPE_EVALUATION,
				RAccuracyComponent.TYPE_EVALUATION_ACCURACY, 640, 140);
		accuracy.getDataMap().put(REVComponent.ATTR_EVALUATION_LOG_FUNCTION,
				attr(REVComponent.ATTR_EVALUATION_LOG_FUNCTION, ">0.9"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_PRED,
				attr(RAccuracyComponent.ATTR_EVAL_PRED, "mlr3_pred"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_DATA,
				attr(RAccuracyComponent.ATTR_EVAL_REF_DATA, "iris"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_VAR,
				attr(RAccuracyComponent.ATTR_EVAL_REF_VAR, "Species"));

		RMGraphCell explanation = cell(factory, "ex1", REXComponent.TYPE_EXPLANATION,
				REXComponent.TYPE_EXPLANATION_MODEL, 940, 140);
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_PRED,
				attr(RAccuracyComponent.ATTR_EVAL_PRED, "mlr3_pred"));
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_DATA,
				attr(RAccuracyComponent.ATTR_EVAL_REF_DATA, "iris"));
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_VAR,
				attr(RAccuracyComponent.ATTR_EVAL_REF_VAR, "Species"));
		explanation.getDataMap().put(RModelComponent.ATTR_MODEL_VAR,
				attr(RModelComponent.ATTR_MODEL_VAR, "mlr3_learner"));

		List<RMGraphCell> cells = new ArrayList<RMGraphCell>();
		cells.add(data);
		cells.add(mlr3);
		cells.add(accuracy);
		cells.add(explanation);

		List<RMGraphEdge> edges = new ArrayList<RMGraphEdge>();
		edges.add(edge(cells.get(0), cells.get(1)));
		edges.add(edge(cells.get(1), cells.get(2)));
		edges.add(edge(cells.get(2), cells.get(3)));

		RMAppContext.set(RMAppConst.RM_GRAPH, graph);
		cache.insert(cells.toArray());
		cache.insert(edges.toArray());

		com.rm.app.io.RMXMLSaver.saveToXML(
				new java.io.File(FLOW).getAbsolutePath());

		// verify: re-decode and assert the chain is there
		XMLDecoder v = new XMLDecoder(new BufferedInputStream(
				new FileInputStream(FLOW)));
		GraphLayoutCache check = (GraphLayoutCache) v.readObject();
		v.close();
		int found = 0;
		for (Object o : check.getVisibleSet()) {
			if (o instanceof RMGraphCell) {
				RMGraphCell c = (RMGraphCell) o;
				if (RModelComponent.TYPE_MODEL_MLR3.equals(c.getKey())) {
					found++;
					assertNotNull(c.getViewLabel(), "the mlr3 cell has a view label");
					assertTrue(GraphConstants.getIcon(c.getAttributes()) != null,
							"the mlr3 cell carries its icon");
					assertEquals("classif.svm",
							c.getDataMap().get(RMLR3Component.ATTR_MLR3_LEARNER)
									.getValue(), "the learner attribute");
				}
			}
		}
		assertEquals(1, found, "the mlr3 cell must be in the saved flow");
		System.out.println("AddMlr3DemoFlowIT ok: the mlr3 demo flow is written");
	}

	private static RMGraphCell cell(RMGraphFactory factory, String id,
			String classifierKey, String key, int x, int y) {
		RMGraphCell cell = factory.createCell(new Point2D.Double(x, y),
				RMResources.getString(key + RMResources.SUFFIX_LABEL),
				RMResources.getString(key + RMResources.SUFFIX_ICON), 30, 30);
		cell.setId(id);
		cell.setKey(key);
		cell.setClassifierKey(classifierKey);
		cell.setName(RMResources.getString(key + RMResources.SUFFIX_LABEL));
		cell.setViewLabel(RMResources.getString(key
				+ RMResources.SUFFIX_VIEWLABEL));
		cell.setPosX(Double.valueOf(x));
		cell.setPosY(Double.valueOf(y));
		cell.setAllowsChildren(true);
		cell.add(new DefaultPort());
		return cell;
	}

	private static RMGraphEdge edge(RMGraphCell src, RMGraphCell tgt) {
		RMGraphEdge e = new RMGraphEdge();
		e.setSource(src.getChildren().get(0));
		e.setTarget(tgt.getChildren().get(0));
		e.setSourceType(src.getClassifierKey());
		e.setSourceId(src.getId());
		e.setTargetType(tgt.getClassifierKey());
		e.setTargetId(tgt.getId());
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
