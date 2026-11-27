package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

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
import com.rm.app.graph.RMGraphFactory;
import com.rm.app.graph.RMModel;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.component.data.RDataComponent;
import com.rm.app.r.component.data.RDataImportComponent;
import com.rm.app.r.component.data.RDataSplitComponent;
import com.rm.app.r.component.evaluation.RAccuracyComponent;
import com.rm.app.r.component.evaluation.RConfusionComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.explanation.REXComponent;
import com.rm.app.r.component.model.RModelComponent;
import com.rm.app.r.component.model.RNNComponent;
import com.rm.app.r.component.model.RPredictComponent;
import com.rm.app.r.flow.RFlow;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;
import com.rm.app.validate.RMFlowValidator;

/**
 * A model-family flow that ends with an explanation: the display window states
 * what the run measured.
 *
 * <p>The flow: import(demo/data/iris.csv) → split(70/30, seed 42) →
 * model.nn(Species ~ ., size 5, maxit 1000, seed 42) → model.predict(class)
 * → evaluation.accuracy(>0.9 gate) → evaluation.confusion →
 * explanation.model.
 *
 * <p>Cells, ports and edges are built the way a GUI drag-connect produces
 * them; the items run synchronously through the RMEngine facade, the same way
 * the studio runs them, and the explanation writes into the display window the
 * flow shows at the end.
 *
 * <p>The asserted values are the ones the metric components measured in the
 * same run, so the display cannot state something the flow did not produce.
 */
class ModelExplanationProbeIT {

	private static final int SEED = 42;
	private static final double RATIO = 0.7;
	private static final int SIZE = 5;
	private static final int MAXIT = 1000;

	private static final double RECORDED_ACCURACY = 0.9777777777777777;

	/** Column-major counts, the order R stores a matrix in. */
	private static final int[] RECORDED_COUNTS = { 12, 0, 0, 0, 15, 0, 0, 1, 17 };

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for ModelExplanationProbeIT");
		assertNotNull(RMEngine.MAINRCONSOLE, "console for ModelExplanationProbeIT");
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
	@DisplayName("P-EXPL — a model flow states its measured outcome in the display window")
	void modelFlowExplainsItsOutcome() throws Exception {
		buildGuiEquivalentFlow();

		boolean valid = RMFlowValidator.isValidResearchFlow(RMAppContext.getGraph());
		assertTrue(valid,
				"the seven-cell flow must validate — validator said: "
						+ com.rm.app.validate.RMFlowValidationMessage.getErrorMessage());

		RFlow flow = (RFlow) buildRunnableFlows().get(0);
		RFlowProperties props = flow.getProperties();
		List items = itemsOf(flow);
		assertEquals(7, items.size(),
				"the flow must carry seven items (import, split, nn, predict, accuracy, confusion, explanation)");

		runItemsManually(items, props);

		assertTrue(!TextWindow.info.isEmpty(),
				"the explanation must write into the display window");

		String display = TextWindow.info.get(TextWindow.info.size() - 1);
		assertTrue(display.contains("nn_model"),
				"the display must name the model — got: " + display);
		assertTrue(display.contains("test$Species"),
				"the display must name the reference — got: " + display);
		assertTrue(display.contains("pred_class"),
				"the display must name the prediction — got: " + display);

		assertEquals(RECORDED_ACCURACY, statedAccuracy(display), 1e-9,
				"the display must state the measured accuracy — got: " + display);
		assertTrue(display.contains("44 of 45 correct"),
				"the display must state the correct-out-of-total count — got: " + display);

		// the counts the display shows must equal the counts R measured
		double accuracy = RMEngine.R
				.eval("as.numeric(caret::confusionMatrix(pred_class, test$Species)$overall[\"Accuracy\"])")
				.asDoubles()[0];
		assertEquals(RECORDED_ACCURACY, accuracy, 1e-9,
				"the measured accuracy must match the recorded pin");
		int[] counts = RMEngine.R.eval("as.integer(table(pred_class, test$Species))")
				.asIntegers();
		assertEquals(RECORDED_COUNTS.length, counts.length,
				"the measured confusion vector length");
		for (int i = 0; i < counts.length; i++) {
			assertEquals(RECORDED_COUNTS[i], counts[i],
					"measured confusion cell " + i + " (±0 — exact at fixed seed)");
		}
		for (int i = 0; i < counts.length; i++) {
			assertTrue(display.contains(String.valueOf(counts[i])),
					"the display must show the measured count " + counts[i]
							+ " — got: " + display);
		}
	}

	/** The accuracy the display states, read back from the display text. */
	private static double statedAccuracy(String display) {
		java.util.regex.Matcher m = java.util.regex.Pattern
				.compile("Accuracy: ([0-9.]+)").matcher(display);
		assertTrue(m.find(), "the display must state an accuracy — got: " + display);
		return Double.parseDouble(m.group(1));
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
				RModelComponent.TYPE_MODEL_NN);
		nn.getDataMap().put(RNNComponent.ATTR_MODEL_FORMULA,
				attr(RNNComponent.ATTR_MODEL_FORMULA, "Species ~ ."));
		nn.getDataMap().put(RNNComponent.ATTR_MODEL_DATA,
				attr(RNNComponent.ATTR_MODEL_DATA, "train"));
		nn.getDataMap().put(RNNComponent.ATTR_MODEL_SIZE,
				attr(RNNComponent.ATTR_MODEL_SIZE, String.valueOf(SIZE)));
		nn.getDataMap().put(RNNComponent.ATTR_MODEL_MAXIT,
				attr(RNNComponent.ATTR_MODEL_MAXIT, String.valueOf(MAXIT)));
		nn.getDataMap().put(RNNComponent.ATTR_MODEL_SEED,
				attr(RNNComponent.ATTR_MODEL_SEED, String.valueOf(SEED)));
		nn.getDataMap().put(RNNComponent.ATTR_MODEL_VAR,
				attr(RNNComponent.ATTR_MODEL_VAR, "nn_model"));

		RMGraphCell predict = newCell("pd1", RModelComponent.TYPE_MODEL,
				RModelComponent.TYPE_MODEL_PREDICT);
		predict.getDataMap().put(RPredictComponent.ATTR_PREDICT_MODEL_VAR,
				attr(RPredictComponent.ATTR_PREDICT_MODEL_VAR, "nn_model"));
		predict.getDataMap().put(RPredictComponent.ATTR_PREDICT_NEWDATA,
				attr(RPredictComponent.ATTR_PREDICT_NEWDATA, "test"));
		predict.getDataMap().put(RPredictComponent.ATTR_PREDICT_OUTPUT,
				attr(RPredictComponent.ATTR_PREDICT_OUTPUT, "pred_class"));

		RMGraphCell accuracy = newCell("ac1", REVComponent.TYPE_EVALUATION,
				RAccuracyComponent.TYPE_EVALUATION_ACCURACY);
		accuracy.getDataMap().put(REVComponent.ATTR_EVALUATION_LOG_FUNCTION,
				attr(REVComponent.ATTR_EVALUATION_LOG_FUNCTION, ">0.9"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_PRED,
				attr(RAccuracyComponent.ATTR_EVAL_PRED, "pred_class"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_DATA,
				attr(RAccuracyComponent.ATTR_EVAL_REF_DATA, "test"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_VAR,
				attr(RAccuracyComponent.ATTR_EVAL_REF_VAR, "Species"));

		RMGraphCell confusion = newCell("cf1", REVComponent.TYPE_EVALUATION,
				RConfusionComponent.TYPE_EVALUATION_CONFUSION);
		confusion.getDataMap().put(RConfusionComponent.ATTR_EVAL_PRED,
				attr(RConfusionComponent.ATTR_EVAL_PRED, "pred_class"));
		confusion.getDataMap().put(RConfusionComponent.ATTR_EVAL_REF_DATA,
				attr(RConfusionComponent.ATTR_EVAL_REF_DATA, "test"));
		confusion.getDataMap().put(RConfusionComponent.ATTR_EVAL_REF_VAR,
				attr(RConfusionComponent.ATTR_EVAL_REF_VAR, "Species"));

		RMGraphCell explanation = newCell("ex1", REXComponent.TYPE_EXPLANATION,
				REXComponent.TYPE_EXPLANATION_MODEL);
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_PRED,
				attr(RAccuracyComponent.ATTR_EVAL_PRED, "pred_class"));
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_DATA,
				attr(RAccuracyComponent.ATTR_EVAL_REF_DATA, "test"));
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_VAR,
				attr(RAccuracyComponent.ATTR_EVAL_REF_VAR, "Species"));
		explanation.getDataMap().put(RModelComponent.ATTR_MODEL_VAR,
				attr(RModelComponent.ATTR_MODEL_VAR, "nn_model"));

		cache.insert(new Object[] { data, split, nn, predict, accuracy,
				confusion, explanation });

		RMGraphEdge e1 = newEdge(data, split);
		RMGraphEdge e2 = newEdge(split, nn);
		RMGraphEdge e3 = newEdge(nn, predict);
		RMGraphEdge e4 = newEdge(predict, accuracy);
		RMGraphEdge e5 = newEdge(accuracy, confusion);
		RMGraphEdge e6 = newEdge(confusion, explanation);
		cache.insert(new Object[] { e1, e2, e3, e4, e5, e6 });

		link(e1);
		link(e2);
		link(e3);
		link(e4);
		link(e5);
		link(e6);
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

	/** Reflect RHelper.getRResearchFlow(List) — private static. */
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

	/** Reflect RFlow's private items list. */
	@SuppressWarnings("unchecked")
	private static List itemsOf(RFlow flow) throws Exception {
		java.lang.reflect.Field f = RFlow.class.getDeclaredField("items");
		f.setAccessible(true);
		return (List) f.get(flow);
	}
}
