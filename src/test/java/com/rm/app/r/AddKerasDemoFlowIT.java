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
import com.rm.app.r.component.data.RKerasSplitComponent;
import com.rm.app.r.component.evaluation.RKerasEvaluateComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.model.RKerasModelComponent;
import com.rm.app.r.component.model.RModelComponent;

/**
 * One-off authoring harness (no ProbeIT segment, so the failsafe includes
 * never pick it up; run explicitly with
 * {@code -Dit.test=AddKerasDemoFlowIT -Drmls.flow.rewrite=true}).
 *
 * Writes the keras MLP demo flow through the product's save path.
 */
public class AddKerasDemoFlowIT {

	private static final String FLOW = "demo/flows/keras-synth.rmls";

	private static void requireWriteConsent() {
		if (!"true".equalsIgnoreCase(System.getProperty("rmls.flow.rewrite"))) {
			throw new IllegalStateException(
					"this harness writes " + FLOW + " - run it with -Drmls.flow.rewrite=true");
		}
	}

	@Test
	void writesTheArimaDemoFlow() throws Exception {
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

		RMGraphCell data = cell(factory, "d1", RDataComponent.TYPE_DATA_MODEL,
				RDataComponent.TYPE_DATA_MODEL_IMP, 40, 140);
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_TYPE,
				attr(RDataImportComponent.ATTR_DATA_MODEL_TYPE,
						RDataImportComponent.VALUEOF_DATA_MODEL_TYPE_RAWDATA));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_LOCATION,
				attr(RDataImportComponent.ATTR_DATA_MODEL_LOCATION,
						"demo/data/synth4.csv"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME,
				attr(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME, "synth"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION,
				attr(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION, ","));

		RMGraphCell split = cell(factory, "ks1", RDataComponent.TYPE_DATA_MODEL,
				RKerasSplitComponent.TYPE_DATA_MODEL_KERASSPLIT, 240, 140);
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_INPUT,
				attr(RKerasSplitComponent.ATTR_KS_INPUT, "synth"));
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_TARGET,
				attr(RKerasSplitComponent.ATTR_KS_TARGET, "label"));
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_RATIO,
				attr(RKerasSplitComponent.ATTR_KS_RATIO, "0.7"));
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_SEED,
				attr(RKerasSplitComponent.ATTR_KS_SEED, "42"));
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_PYTHON,
				attr(RKerasSplitComponent.ATTR_KS_PYTHON,
						"C:/Users/harry/scoop/persist/tfenv/Scripts/python.exe"));

		RMGraphCell kmodel = cell(factory, "km1", RModelComponent.TYPE_MODEL,
				RKerasModelComponent.TYPE_MODEL_KERAS, 440, 140);
		kmodel.getDataMap().put(RKerasModelComponent.ATTR_KM_HIDDEN,
				attr(RKerasModelComponent.ATTR_KM_HIDDEN, "64,32"));
		kmodel.getDataMap().put(RKerasModelComponent.ATTR_KM_LEARNING_RATE,
				attr(RKerasModelComponent.ATTR_KM_LEARNING_RATE, "0.001"));
		kmodel.getDataMap().put(RKerasModelComponent.ATTR_KM_EPOCHS,
				attr(RKerasModelComponent.ATTR_KM_EPOCHS, "50"));
		kmodel.getDataMap().put(RKerasModelComponent.ATTR_KM_BATCH_SIZE,
				attr(RKerasModelComponent.ATTR_KM_BATCH_SIZE, "32"));

		RMGraphCell kacc = cell(factory, "ka1", REVComponent.TYPE_EVALUATION,
				RKerasEvaluateComponent.TYPE_EVALUATION_KERAS_ACC, 640, 140);
		kacc.getDataMap().put(RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_ACC_EXPRESS,
				attr(RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_ACC_EXPRESS, ">0.9"));

		List<RMGraphCell> cells = new ArrayList<RMGraphCell>();
		cells.add(data);
		cells.add(split);
		cells.add(kmodel);
		cells.add(kacc);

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
				if (RKerasModelComponent.TYPE_MODEL_KERAS.equals(c.getKey())) {
					found++;
					assertNotNull(c.getViewLabel(), "the keras cell has a view label");
					assertTrue(GraphConstants.getIcon(c.getAttributes()) != null,
							"the keras cell carries its icon");
					assertEquals("64,32",
							c.getDataMap().get(RKerasModelComponent.ATTR_KM_HIDDEN)
									.getValue(), "the hidden units attribute");
				}
			}
		}
		assertEquals(1, found, "the arima cell must be in the saved flow");
		System.out.println("AddKerasDemoFlowIT ok: the keras demo flow is written");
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
