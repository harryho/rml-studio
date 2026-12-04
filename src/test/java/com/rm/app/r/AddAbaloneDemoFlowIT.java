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
import com.rm.app.r.component.data.RKerasPrepComponent;
import com.rm.app.r.component.data.RKerasSplitComponent;
import com.rm.app.r.component.evaluation.RKerasEvaluateComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.model.RKerasModelComponent;
import com.rm.app.r.component.model.RModelComponent;

/**
 * One-off authoring harness (no ProbeIT segment, so the failsafe includes
 * never pick it up; run explicitly with
 * {@code -Dit.test=AddAbaloneDemoFlowIT -Drmls.flow.rewrite=true}).
 *
 * Writes the keras regression demo flow through the product's save path.
 */
public class AddAbaloneDemoFlowIT {

	private static final String FLOW = "demo/flows/keras-abalone.rmls";

	private static void requireWriteConsent() {
		if (!"true".equalsIgnoreCase(System.getProperty("rmls.flow.rewrite"))) {
			throw new IllegalStateException(
					"this harness writes " + FLOW + " - run it with -Drmls.flow.rewrite=true");
		}
	}

	@Test
	void writesTheAbaloneDemoFlow() throws Exception {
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

		RMGraphCell prep = cell(factory, "kp1", RDataComponent.TYPE_DATA_MODEL,
				RKerasPrepComponent.TYPE_DATA_MODEL_KERASPREP, 40, 140);
		prep.getDataMap().put(RKerasPrepComponent.ATTR_KP_LOCATION,
				attr(RKerasPrepComponent.ATTR_KP_LOCATION,
						"demo/data/abalone.data"));
		prep.getDataMap().put(RKerasPrepComponent.ATTR_KP_DATA_NAME,
				attr(RKerasPrepComponent.ATTR_KP_DATA_NAME, "abalone"));
		prep.getDataMap().put(RKerasPrepComponent.ATTR_KP_COL_NAMES,
				attr(RKerasPrepComponent.ATTR_KP_COL_NAMES,
						"Sex,Length,Diameter,Height,WholeWeight,ShuckedWeight,VisceraWeight,ShellWeight,Rings"));
		prep.getDataMap().put(RKerasPrepComponent.ATTR_KP_ENCODE,
				attr(RKerasPrepComponent.ATTR_KP_ENCODE, "Sex"));
		prep.getDataMap().put(RKerasPrepComponent.ATTR_KP_SEPARATION,
				attr(RKerasPrepComponent.ATTR_KP_SEPARATION, ","));

		RMGraphCell split = cell(factory, "ks1", RDataComponent.TYPE_DATA_MODEL,
				RKerasSplitComponent.TYPE_DATA_MODEL_KERASSPLIT, 240, 140);
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_INPUT,
				attr(RKerasSplitComponent.ATTR_KS_INPUT, "abalone"));
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_TARGET,
				attr(RKerasSplitComponent.ATTR_KS_TARGET, "Rings"));
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_RATIO,
				attr(RKerasSplitComponent.ATTR_KS_RATIO, "0.8"));
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_SEED,
				attr(RKerasSplitComponent.ATTR_KS_SEED, "42"));
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_PYTHON,
				attr(RKerasSplitComponent.ATTR_KS_PYTHON,
						"C:/Users/harry/scoop/persist/tfenv/Scripts/python.exe"));

		RMGraphCell kmodel = cell(factory, "km1", RModelComponent.TYPE_MODEL,
				RKerasModelComponent.TYPE_MODEL_KERAS, 440, 140);
		kmodel.getDataMap().put(RKerasModelComponent.ATTR_KM_HIDDEN,
				attr(RKerasModelComponent.ATTR_KM_HIDDEN, "256,256"));
		kmodel.getDataMap().put(RKerasModelComponent.ATTR_KM_LEARNING_RATE,
				attr(RKerasModelComponent.ATTR_KM_LEARNING_RATE, "0.001"));
		kmodel.getDataMap().put(RKerasModelComponent.ATTR_KM_EPOCHS,
				attr(RKerasModelComponent.ATTR_KM_EPOCHS, "50"));
		kmodel.getDataMap().put(RKerasModelComponent.ATTR_KM_BATCH_SIZE,
				attr(RKerasModelComponent.ATTR_KM_BATCH_SIZE, "64"));
		kmodel.getDataMap().put(RKerasModelComponent.ATTR_KM_TASK,
				attr(RKerasModelComponent.ATTR_KM_TASK, "regression"));
		kmodel.getDataMap().put(RKerasModelComponent.ATTR_KM_BATCHNORM,
				attr(RKerasModelComponent.ATTR_KM_BATCHNORM, "true"));
		kmodel.getDataMap().put(RKerasModelComponent.ATTR_KM_DROPOUT,
				attr(RKerasModelComponent.ATTR_KM_DROPOUT, "0.3"));

		RMGraphCell kacc = cell(factory, "ka1", REVComponent.TYPE_EVALUATION,
				RKerasEvaluateComponent.TYPE_EVALUATION_KERAS_ACC, 640, 140);
		kacc.getDataMap().put(RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_ACC_EXPRESS,
				attr(RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_ACC_EXPRESS, "<2.5"));
		kacc.getDataMap().put(RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_TASK,
				attr(RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_TASK, "regression"));

		List<RMGraphCell> cells = new ArrayList<RMGraphCell>();
		cells.add(prep);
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
					assertEquals("256,256",
							c.getDataMap().get(RKerasModelComponent.ATTR_KM_HIDDEN)
									.getValue(), "the hidden units attribute");
					assertEquals("regression",
							c.getDataMap().get(RKerasModelComponent.ATTR_KM_TASK)
									.getValue(), "the task attribute");
				}
				if (RKerasEvaluateComponent.TYPE_EVALUATION_KERAS_ACC.equals(c.getKey())) {
					assertEquals("<2.5",
							c.getDataMap()
									.get(RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_ACC_EXPRESS)
									.getValue(), "the logic function attribute");
					assertEquals("regression",
							c.getDataMap()
									.get(RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_TASK)
									.getValue(), "the evaluation task attribute");
				}
				if (RKerasPrepComponent.TYPE_DATA_MODEL_KERASPREP.equals(c.getKey())) {
					assertEquals("demo/data/abalone.data",
							c.getDataMap().get(RKerasPrepComponent.ATTR_KP_LOCATION)
									.getValue(), "the data file attribute");
					assertEquals("Sex",
							c.getDataMap().get(RKerasPrepComponent.ATTR_KP_ENCODE)
									.getValue(), "the encoded column attribute");
				}
			}
		}
		assertEquals(1, found, "the keras cell must be in the saved flow");
		System.out.println("AddAbaloneDemoFlowIT ok: the abalone demo flow is written");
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
