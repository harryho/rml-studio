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
import com.rm.app.r.component.data.RDataSplitComponent;
import com.rm.app.r.component.evaluation.RAccuracyComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.explanation.REXComponent;
import com.rm.app.r.component.model.RModelComponent;
import com.rm.app.r.component.model.RNeuralnetComponent;

/**
 * One-off authoring harness (no ProbeIT segment, so the failsafe includes
 * never pick it up; run explicitly with
 * {@code -Dit.test=AddNeuralnetDemoFlowIT -Drmls.flow.rewrite=true}).
 *
 * Writes the neuralnet demo flow through the product's save path.
 */
public class AddNeuralnetDemoFlowIT {

	private static final String FLOW = "demo/flows/neuralnet-iris.rmls";

	private static void requireWriteConsent() {
		if (!"true".equalsIgnoreCase(System.getProperty("rmls.flow.rewrite"))) {
			throw new IllegalStateException(
					"this harness writes " + FLOW + " - run it with -Drmls.flow.rewrite=true");
		}
	}

	@Test
	void writesTheNeuralnetDemoFlow() throws Exception {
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
						"demo/data/iris.csv"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME,
				attr(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME, "iris"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION,
				attr(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION, ","));

		RMGraphCell split = cell(factory, "sp1", RDataComponent.TYPE_DATA_MODEL,
				RDataSplitComponent.TYPE_DATA_MODEL_SPLIT, 240, 140);
		split.getDataMap().put(RDataSplitComponent.ATTR_SPLIT_INPUT,
				attr(RDataSplitComponent.ATTR_SPLIT_INPUT, "iris"));
		split.getDataMap().put(RDataSplitComponent.ATTR_SPLIT_RATIO,
				attr(RDataSplitComponent.ATTR_SPLIT_RATIO, "0.7"));
		split.getDataMap().put(RDataSplitComponent.ATTR_SPLIT_SEED,
				attr(RDataSplitComponent.ATTR_SPLIT_SEED, "42"));
		split.getDataMap().put(RDataSplitComponent.ATTR_SPLIT_TRAIN_NAME,
				attr(RDataSplitComponent.ATTR_SPLIT_TRAIN_NAME, "train"));
		split.getDataMap().put(RDataSplitComponent.ATTR_SPLIT_TEST_NAME,
				attr(RDataSplitComponent.ATTR_SPLIT_TEST_NAME, "test"));

		RMGraphCell nn = cell(factory, "nn1", RModelComponent.TYPE_MODEL,
				RModelComponent.TYPE_MODEL_NEURALNET, 440, 140);
		nn.getDataMap().put(RNeuralnetComponent.ATTR_NN_FORMULA,
				attr(RNeuralnetComponent.ATTR_NN_FORMULA, "Species ~ ."));
		nn.getDataMap().put(RNeuralnetComponent.ATTR_NN_TRAIN,
				attr(RNeuralnetComponent.ATTR_NN_TRAIN, "train"));
		nn.getDataMap().put(RNeuralnetComponent.ATTR_NN_TEST,
				attr(RNeuralnetComponent.ATTR_NN_TEST, "test"));
		nn.getDataMap().put(RNeuralnetComponent.ATTR_NN_HIDDEN,
				attr(RNeuralnetComponent.ATTR_NN_HIDDEN, "c(4, 2)"));
		nn.getDataMap().put(RNeuralnetComponent.ATTR_NN_THRESHOLD,
				attr(RNeuralnetComponent.ATTR_NN_THRESHOLD, "0.01"));
		nn.getDataMap().put(RNeuralnetComponent.ATTR_NN_STEPMAX,
				attr(RNeuralnetComponent.ATTR_NN_STEPMAX, "1e+06"));
		nn.getDataMap().put(RNeuralnetComponent.ATTR_NN_SEED,
				attr(RNeuralnetComponent.ATTR_NN_SEED, "42"));
		nn.getDataMap().put(RNeuralnetComponent.ATTR_NN_MODEL_VAR,
				attr(RNeuralnetComponent.ATTR_NN_MODEL_VAR, "nn_model"));
		nn.getDataMap().put(RNeuralnetComponent.ATTR_NN_PREDICTION,
				attr(RNeuralnetComponent.ATTR_NN_PREDICTION, "nn_pred"));
		nn.getDataMap().put(RNeuralnetComponent.ATTR_NN_REFERENCE,
				attr(RNeuralnetComponent.ATTR_NN_REFERENCE, "test"));
		nn.getDataMap().put(RNeuralnetComponent.ATTR_NN_REFERENCE_VAR,
				attr(RNeuralnetComponent.ATTR_NN_REFERENCE_VAR, "Species"));

		RMGraphCell accuracy = cell(factory, "ac1", REVComponent.TYPE_EVALUATION,
				RAccuracyComponent.TYPE_EVALUATION_ACCURACY, 640, 140);
		accuracy.getDataMap().put(REVComponent.ATTR_EVALUATION_LOG_FUNCTION,
				attr(REVComponent.ATTR_EVALUATION_LOG_FUNCTION, ">0.9"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_PRED,
				attr(RAccuracyComponent.ATTR_EVAL_PRED, "nn_pred"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_DATA,
				attr(RAccuracyComponent.ATTR_EVAL_REF_DATA, "test"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_VAR,
				attr(RAccuracyComponent.ATTR_EVAL_REF_VAR, "Species"));

		RMGraphCell explanation = cell(factory, "ex1", REXComponent.TYPE_EXPLANATION,
				REXComponent.TYPE_EXPLANATION_MODEL, 840, 140);
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_PRED,
				attr(RAccuracyComponent.ATTR_EVAL_PRED, "nn_pred"));
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_DATA,
				attr(RAccuracyComponent.ATTR_EVAL_REF_DATA, "test"));
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_VAR,
				attr(RAccuracyComponent.ATTR_EVAL_REF_VAR, "Species"));
		explanation.getDataMap().put(RModelComponent.ATTR_MODEL_VAR,
				attr(RModelComponent.ATTR_MODEL_VAR, "nn_model"));

		List<RMGraphCell> cells = new ArrayList<RMGraphCell>();
		cells.add(data);
		cells.add(split);
		cells.add(nn);
		cells.add(accuracy);
		cells.add(explanation);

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
				if (RModelComponent.TYPE_MODEL_NEURALNET.equals(c.getKey())) {
					found++;
					assertNotNull(c.getViewLabel(), "the neuralnet cell has a view label");
					assertTrue(GraphConstants.getIcon(c.getAttributes()) != null,
							"the neuralnet cell carries its icon");
					assertEquals("c(4, 2)",
							c.getDataMap().get(RNeuralnetComponent.ATTR_NN_HIDDEN)
									.getValue(), "the hidden layers attribute");
				}
			}
		}
		assertEquals(1, found, "the neuralnet cell must be in the saved flow");
		System.out.println("AddNeuralnetDemoFlowIT ok: the neuralnet demo flow is written");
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
