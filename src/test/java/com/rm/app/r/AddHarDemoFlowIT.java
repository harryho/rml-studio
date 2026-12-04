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
import com.rm.app.r.component.data.RSeqReshapeComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.evaluation.RKerasConfusionComponent;
import com.rm.app.r.component.model.RKerasLSTMComponent;
import com.rm.app.r.component.model.RModelComponent;

/**
 * One-off authoring harness (no ProbeIT segment, so the failsafe includes
 * never pick it up; run explicitly with
 * {@code -Dit.test=AddHarDemoFlowIT -Drmls.flow.rewrite=true}).
 *
 * Writes the HAR LSTM demo flow through the product's save path.
 */
public class AddHarDemoFlowIT {

	private static final String FLOW = "demo/flows/keras-har.rmls";

	private static void requireWriteConsent() {
		if (!"true".equalsIgnoreCase(System.getProperty("rmls.flow.rewrite"))) {
			throw new IllegalStateException(
					"this harness writes " + FLOW + " - run it with -Drmls.flow.rewrite=true");
		}
	}

	@Test
	void writesTheHarDemoFlow() throws Exception {
		requireWriteConsent();
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		RMResources.addBundle("com.rm.config.rmcomponent");

		RMGraphFactory factory = new RMGraphFactory();
		RMModel model = new RMModel();
		GraphLayoutCache cache = new GraphLayoutCache(model,
				new RMCellViewFactory(), true);
		RMGraph graph = new RMGraph(model);
		graph.setGraphLayoutCache(cache);

		RMGraphCell reshape = cell(factory, "sr1", RDataComponent.TYPE_DATA_MODEL,
				RSeqReshapeComponent.TYPE_DATA_MODEL_SEQRESHAPE, 40, 140);
		reshape.getDataMap().put(RSeqReshapeComponent.ATTR_SR_ROOT,
				attr(RSeqReshapeComponent.ATTR_SR_ROOT,
						"demo/data/UCI HAR Dataset"));
		reshape.getDataMap().put(RSeqReshapeComponent.ATTR_SR_WINDOW,
				attr(RSeqReshapeComponent.ATTR_SR_WINDOW, "128"));
		reshape.getDataMap().put(RSeqReshapeComponent.ATTR_SR_AXES,
				attr(RSeqReshapeComponent.ATTR_SR_AXES, "9"));
		reshape.getDataMap().put(RSeqReshapeComponent.ATTR_SR_CLASSES,
				attr(RSeqReshapeComponent.ATTR_SR_CLASSES, "6"));
		reshape.getDataMap().put(RSeqReshapeComponent.ATTR_SR_PYTHON,
				attr(RSeqReshapeComponent.ATTR_SR_PYTHON,
						"C:/Users/harry/scoop/persist/tfenv/Scripts/python.exe"));

		RMGraphCell lstm = cell(factory, "kl1", RModelComponent.TYPE_MODEL,
				RKerasLSTMComponent.TYPE_MODEL_KERASLSTM, 260, 140);
		lstm.getDataMap().put(RKerasLSTMComponent.ATTR_KL_DENSE_UNITS,
				attr(RKerasLSTMComponent.ATTR_KL_DENSE_UNITS, "64"));
		lstm.getDataMap().put(RKerasLSTMComponent.ATTR_KL_UNITS,
				attr(RKerasLSTMComponent.ATTR_KL_UNITS, "64"));
		lstm.getDataMap().put(RKerasLSTMComponent.ATTR_KL_L2,
				attr(RKerasLSTMComponent.ATTR_KL_L2, "0.0015"));
		lstm.getDataMap().put(RKerasLSTMComponent.ATTR_KL_LEARNING_RATE,
				attr(RKerasLSTMComponent.ATTR_KL_LEARNING_RATE, "0.0025"));
		lstm.getDataMap().put(RKerasLSTMComponent.ATTR_KL_EPOCHS,
				attr(RKerasLSTMComponent.ATTR_KL_EPOCHS, "50"));
		lstm.getDataMap().put(RKerasLSTMComponent.ATTR_KL_BATCH_SIZE,
				attr(RKerasLSTMComponent.ATTR_KL_BATCH_SIZE, "1024"));
		lstm.getDataMap().put(RKerasLSTMComponent.ATTR_KL_SEED,
				attr(RKerasLSTMComponent.ATTR_KL_SEED, "42"));

		RMGraphCell confusion = cell(factory, "kc1", REVComponent.TYPE_EVALUATION,
				RKerasConfusionComponent.TYPE_EVALUATION_KERAS_CONFUSION, 480, 140);
		confusion.getDataMap().put(
				RKerasConfusionComponent.ATTR_EVALUATION_KERAS_CONF_EXPRESS,
				attr(RKerasConfusionComponent.ATTR_EVALUATION_KERAS_CONF_EXPRESS,
						">0.85"));

		List<RMGraphCell> cells = new ArrayList<RMGraphCell>();
		cells.add(reshape);
		cells.add(lstm);
		cells.add(confusion);

		List<RMGraphEdge> edges = new ArrayList<RMGraphEdge>();
		for (int i = 0; i < cells.size() - 1; i++) {
			edges.add(edge(cells.get(i), cells.get(i + 1)));
		}

		RMAppContext.set(RMAppConst.RM_GRAPH, graph);
		cache.insert(cells.toArray());
		cache.insert(edges.toArray());

		com.rm.app.io.RMXMLSaver.saveToXML(
				new java.io.File(FLOW).getAbsolutePath());

		XMLDecoder v = new XMLDecoder(new BufferedInputStream(
				new FileInputStream(FLOW)));
		GraphLayoutCache check = (GraphLayoutCache) v.readObject();
		v.close();
		int found = 0;
		for (Object o : check.getVisibleSet()) {
			if (o instanceof RMGraphCell) {
				RMGraphCell c = (RMGraphCell) o;
				if (RKerasLSTMComponent.TYPE_MODEL_KERASLSTM.equals(c.getKey())) {
					found++;
					assertNotNull(c.getViewLabel(), "the lstm cell has a view label");
					assertTrue(GraphConstants.getIcon(c.getAttributes()) != null,
							"the lstm cell carries its icon");
					assertEquals("50",
							c.getDataMap().get(RKerasLSTMComponent.ATTR_KL_EPOCHS)
									.getValue(), "the epochs attribute");
				}
				if (RSeqReshapeComponent.TYPE_DATA_MODEL_SEQRESHAPE.equals(c.getKey())) {
					assertEquals("demo/data/UCI HAR Dataset",
							c.getDataMap().get(RSeqReshapeComponent.ATTR_SR_ROOT)
									.getValue(), "the dataset folder attribute");
					assertEquals("6",
							c.getDataMap().get(RSeqReshapeComponent.ATTR_SR_CLASSES)
									.getValue(), "the class count attribute");
				}
				if (RKerasConfusionComponent.TYPE_EVALUATION_KERAS_CONFUSION.equals(c.getKey())) {
					assertEquals(">0.85",
							c.getDataMap()
									.get(RKerasConfusionComponent.ATTR_EVALUATION_KERAS_CONF_EXPRESS)
									.getValue(), "the logic function attribute");
				}
			}
		}
		assertEquals(1, found, "the lstm cell must be in the saved flow");
		System.out.println("AddHarDemoFlowIT ok: the HAR demo flow is written");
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
