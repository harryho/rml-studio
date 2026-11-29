package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.File;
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
import com.rm.app.r.component.data.RDataComponent;
import com.rm.app.r.component.data.RDataImportComponent;
import com.rm.app.r.component.data.RDataSplitComponent;
import com.rm.app.r.component.evaluation.RAccuracyComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.explanation.REXComponent;
import com.rm.app.r.component.model.RModelComponent;
import com.rm.app.r.component.model.RNeuralnetComponent;
import com.rm.app.r.flow.RFlow;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;
import com.rm.app.validate.RMFlowValidator;

/**
 * The neuralnet model on iris: the split, the training, the prediction over
 * the held-out part, the architecture plot and the stated outcome.
 *
 * <p>The flow: import(demo/data/iris.csv) → split(70/30, seed 42) →
 * model.neuralnet → evaluation.accuracy(>0.9 gate) → explanation.model. The
 * split, the accuracy threshold and the explanation are the components T1
 * and T9 built; only the model is new.
 */
class NeuralnetIrisProbeIT {

	private static final int SEED = 42;
	private static final double RATIO = 0.7;

	private static final double RECORDED_ACCURACY = 1.0;

	/** Column-major counts, the order R stores a matrix in. */
	private static final int[] RECORDED_COUNTS = { 12, 0, 0, 0, 15, 0, 0, 0, 18 };

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for NeuralnetIrisProbeIT");
		assertNotNull(RMEngine.MAINRCONSOLE, "console for NeuralnetIrisProbeIT");
		bootstrapGraph();
		TextWindow.info.clear();
	}

	private static void bootstrapGraph() {
		RMAppContext.set(RMAppConst.RM_GRAPH, new RMGraph(new RMModel()));
		RMAppContext.set(RMAppConst.RM_GRAPH_CELL_VIEW_FACTORY,
				new RMCellViewFactory());
		RMAppContext.getGraph().getGraphLayoutCache()
				.setFactory(new RMCellViewFactory());
	}

	@Test
	@DisplayName("P-NNET — the neuralnet model trains, predicts and explains itself")
	void neuralnetModelRunsAndExplains() throws Exception {
		buildGuiEquivalentFlow();

		assertTrue(RMFlowValidator.isValidResearchFlow(RMAppContext.getGraph()),
				"the neuralnet flow must validate — validator said: "
						+ com.rm.app.validate.RMFlowValidationMessage.getErrorMessage());

		RFlow flow = (RFlow) buildRunnableFlows().get(0);
		RFlowProperties props = flow.getProperties();
		if (RMAppContext.cachePath == null) {
			RMAppContext.cachePath = RMAppContext.applicationPath + "/target/";
		}
		props.setPngFile(RMAppContext.cachePath + "neuralnet-iris-probe.png");
		List items = itemsOf(flow);
		assertEquals(5, items.size(),
				"the flow must carry five items (import, split, neuralnet, accuracy, explanation)");

		runItemsManually(items, props);
		RMEngine.execute("dev.off()", false);

		double accuracy = RMEngine.R
				.eval("as.numeric(caret::confusionMatrix(nn_pred, test$Species)$overall[['Accuracy']])")
				.asDoubles()[0];
		assertEquals(RECORDED_ACCURACY, accuracy, 1e-6,
				"the neuralnet accuracy must match the recorded pin");
		int[] counts = RMEngine.R
				.eval("as.integer(caret::confusionMatrix(nn_pred, test$Species)$table)")
				.asIntegers();
		assertEquals(RECORDED_COUNTS.length, counts.length,
				"the measured confusion vector length");
		for (int i = 0; i < counts.length; i++) {
			assertEquals(RECORDED_COUNTS[i], counts[i],
					"measured confusion cell " + i + " (±0 — exact at fixed seed)");
		}

		assertTrue(!TextWindow.info.isEmpty(),
				"the neuralnet flow must fill the display window");
		String display = TextWindow.info.get(TextWindow.info.size() - 1);
		assertTrue(display.contains("nn_pred"),
				"the display must name the prediction — got: " + display);
		assertTrue(display.contains("45 of 45 correct"),
				"the display must state the correct count — got: " + display);

		File png = new File(props.getPngFile());
		assertTrue(png.isFile() && png.length() > 0,
				"the architecture plot PNG must be written — "
						+ props.getPngFile());
	}

	private static void buildGuiEquivalentFlow() {
		bootstrapGraph();
		GraphLayoutCache cache = RMAppContext.getGraph().getGraphLayoutCache();

		RMGraphCell data = newCell("d1", RDataComponent.TYPE_DATA_MODEL,
				RDataComponent.TYPE_DATA_MODEL_IMP);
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

		RMGraphCell split = newCell("sp1", RDataComponent.TYPE_DATA_MODEL,
				RDataSplitComponent.TYPE_DATA_MODEL_SPLIT);
		split.getDataMap().put(RDataSplitComponent.ATTR_SPLIT_INPUT,
				attr(RDataSplitComponent.ATTR_SPLIT_INPUT, "iris"));
		split.getDataMap().put(RDataSplitComponent.ATTR_SPLIT_RATIO,
				attr(RDataSplitComponent.ATTR_SPLIT_RATIO, String.valueOf(RATIO)));
		split.getDataMap().put(RDataSplitComponent.ATTR_SPLIT_SEED,
				attr(RDataSplitComponent.ATTR_SPLIT_SEED, String.valueOf(SEED)));
		split.getDataMap().put(RDataSplitComponent.ATTR_SPLIT_TRAIN_NAME,
				attr(RDataSplitComponent.ATTR_SPLIT_TRAIN_NAME, "train"));
		split.getDataMap().put(RDataSplitComponent.ATTR_SPLIT_TEST_NAME,
				attr(RDataSplitComponent.ATTR_SPLIT_TEST_NAME, "test"));

		RMGraphCell nn = newCell("nn1", RModelComponent.TYPE_MODEL,
				RModelComponent.TYPE_MODEL_NEURALNET);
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
				attr(RNeuralnetComponent.ATTR_NN_SEED, String.valueOf(SEED)));
		nn.getDataMap().put(RNeuralnetComponent.ATTR_NN_MODEL_VAR,
				attr(RNeuralnetComponent.ATTR_NN_MODEL_VAR, "nn_model"));
		nn.getDataMap().put(RNeuralnetComponent.ATTR_NN_PREDICTION,
				attr(RNeuralnetComponent.ATTR_NN_PREDICTION, "nn_pred"));
		nn.getDataMap().put(RNeuralnetComponent.ATTR_NN_REFERENCE,
				attr(RNeuralnetComponent.ATTR_NN_REFERENCE, "test"));
		nn.getDataMap().put(RNeuralnetComponent.ATTR_NN_REFERENCE_VAR,
				attr(RNeuralnetComponent.ATTR_NN_REFERENCE_VAR, "Species"));

		RMGraphCell accuracy = newCell("ac1", REVComponent.TYPE_EVALUATION,
				RAccuracyComponent.TYPE_EVALUATION_ACCURACY);
		accuracy.getDataMap().put(REVComponent.ATTR_EVALUATION_LOG_FUNCTION,
				attr(REVComponent.ATTR_EVALUATION_LOG_FUNCTION, ">0.9"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_PRED,
				attr(RAccuracyComponent.ATTR_EVAL_PRED, "nn_pred"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_DATA,
				attr(RAccuracyComponent.ATTR_EVAL_REF_DATA, "test"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_VAR,
				attr(RAccuracyComponent.ATTR_EVAL_REF_VAR, "Species"));

		RMGraphCell explanation = newCell("ex1", REXComponent.TYPE_EXPLANATION,
				REXComponent.TYPE_EXPLANATION_MODEL);
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_PRED,
				attr(RAccuracyComponent.ATTR_EVAL_PRED, "nn_pred"));
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_DATA,
				attr(RAccuracyComponent.ATTR_EVAL_REF_DATA, "test"));
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_VAR,
				attr(RAccuracyComponent.ATTR_EVAL_REF_VAR, "Species"));
		explanation.getDataMap().put(RModelComponent.ATTR_MODEL_VAR,
				attr(RModelComponent.ATTR_MODEL_VAR, "nn_model"));

		cache.insert(new Object[] { data, split, nn, accuracy, explanation });

		RMGraphEdge e1 = newEdge(data, split);
		RMGraphEdge e2 = newEdge(split, nn);
		RMGraphEdge e3 = newEdge(nn, accuracy);
		RMGraphEdge e4 = newEdge(accuracy, explanation);
		cache.insert(new Object[] { e1, e2, e3, e4 });

		link(e1);
		link(e2);
		link(e3);
		link(e4);
	}

	private static void runItemsManually(List items, RFlowProperties props)
			throws Exception {
		int guard = 0;
		for (int i = 0; i < items.size(); i++) {
			if (++guard > 100) {
				fail("driver guard: flow did not terminate");
			}
			RComponent item = (RComponent) items.get(i);
			String cmd = item.getRCommand(props);
			String echo = "";
			if (cmd != null && cmd.trim().length() > 0) {
				echo = RMEngine.executeAndWaitReturn(cmd, 120_000L, false);
				if (echo == null) {
					echo = "";
				}
				if (RFlow.hasError(echo)) {
					fail("component errored (hasError): key="
							+ item.getKey() + "\ncmd=" + cmd + "\necho=" + echo);
				}
			}
			int code = item.handleCallBack(new StringBuffer(echo), props);
			if (code != RComponent.SUCEESS) {
				fail("handleCallBack not SUCCESS: key=" + item.getKey()
						+ " code=" + code + "\ncmd=" + cmd + "\necho=" + echo);
			}
		}
	}

	private static RMGraphCell newCell(String id, String classifierKey,
			String key) {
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

	@SuppressWarnings("unchecked")
	private static List buildRunnableFlows() throws Exception {
		java.lang.reflect.Method m = RHelper.class.getDeclaredMethod(
				"getRResearchFlow", List.class);
		m.setAccessible(true);
		try {
			return (List) m.invoke(null, (Object) RMAppContext.activeRMFlows);
		} catch (java.lang.reflect.InvocationTargetException e) {
			Throwable c = e.getCause();
			if (c instanceof Exception) {
				throw (Exception) c;
			}
			throw e;
		}
	}

	@SuppressWarnings("unchecked")
	private static List itemsOf(RFlow flow) throws Exception {
		java.lang.reflect.Field f = RFlow.class.getDeclaredField("items");
		f.setAccessible(true);
		return (List) f.get(flow);
	}
}
