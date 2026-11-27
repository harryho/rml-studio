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
import com.rm.app.r.component.evaluation.RAccuracyComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.explanation.REXComponent;
import com.rm.app.r.component.model.RMLR3Component;
import com.rm.app.r.component.model.RModelComponent;
import com.rm.app.r.flow.RFlow;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;
import com.rm.app.validate.RMFlowValidator;

/**
 * The mlr3 learner on iris: the task is declared, the learner is trained and
 * scored, the decision boundary is drawn, and the flow states its outcome.
 *
 * <p>The flow: import(demo/data/iris.csv) → model.mlr3 → evaluation.accuracy
 * (>0.9 gate) → explanation.model. The learner predicts on the task's own
 * data, the way the source tutorial does, so the accuracy is the tutorial's
 * resubstitution number.
 */
class Mlr3IrisProbeIT {

	private static final double RECORDED_ACCURACY = 0.973333333333333;

	/** Column-major counts, the order R stores a matrix in. */
	private static final int[] RECORDED_COUNTS = { 50, 0, 0, 0, 48, 2, 0, 2, 48 };

	private static final int RECORDED_PREDICTIONS = 150;

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for Mlr3IrisProbeIT");
		assertNotNull(RMEngine.MAINRCONSOLE, "console for Mlr3IrisProbeIT");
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
	@DisplayName("P-MLR3 — the mlr3 learner trains, scores and explains itself")
	void mlr3LearnerRunsAndExplains() throws Exception {
		buildGuiEquivalentFlow();

		assertTrue(RMFlowValidator.isValidResearchFlow(RMAppContext.getGraph()),
				"the mlr3 flow must validate — validator said: "
						+ com.rm.app.validate.RMFlowValidationMessage.getErrorMessage());

		RFlow flow = (RFlow) buildRunnableFlows().get(0);
		RFlowProperties props = flow.getProperties();
		// the flow's executor names the PNG it shows in the graph window;
		// the probe drives the items itself, so it names it here
		if (RMAppContext.cachePath == null) {
			RMAppContext.cachePath = RMAppContext.applicationPath + "/target/";
		}
		props.setPngFile(RMAppContext.cachePath + "mlr3-iris-probe.png");
		List items = itemsOf(flow);
		assertEquals(4, items.size(),
				"the flow must carry four items (import, mlr3, accuracy, explanation)");

		runItemsManually(items, props);

		// the flow closes the graphics device when it ends; the probe drives
		// the items itself, so it closes it here before reading the plot
		RMEngine.execute("dev.off()", false);

		assertTrue(!TextWindow.info.isEmpty(),
				"the mlr3 flow must fill the display window");
		String display = TextWindow.info.get(TextWindow.info.size() - 1);
		assertTrue(display.contains("mlr3_pred"),
				"the display must name the prediction — got: " + display);
		assertTrue(display.contains("iris$Species"),
				"the display must name the reference — got: " + display);

		// the values the display states must equal the values R measured
		double accuracy = RMEngine.R
				.eval("as.numeric(caret::confusionMatrix(mlr3_pred, iris$Species)$overall[['Accuracy']])")
				.asDoubles()[0];
		assertEquals(RECORDED_ACCURACY, accuracy, 1e-6,
				"the mlr3 accuracy must match the recorded pin");
		int[] counts = RMEngine.R
				.eval("as.integer(caret::confusionMatrix(mlr3_pred, iris$Species)$table)")
				.asIntegers();
		assertEquals(RECORDED_COUNTS.length, counts.length,
				"the measured confusion vector length");
		for (int i = 0; i < counts.length; i++) {
			assertEquals(RECORDED_COUNTS[i], counts[i],
					"measured confusion cell " + i + " (±0 — exact at fixed seed)");
		}
		int predictions = RMEngine.R.eval("length(mlr3_prediction$response)").asIntegers()[0];
		assertEquals(RECORDED_PREDICTIONS, predictions,
				"the learner must predict on every row of the task");

		assertTrue(display.contains("0.9733333"),
				"the display must state the measured accuracy — got: " + display);
		assertTrue(display.contains("146 of 150 correct"),
				"the display must state the correct count — got: " + display);

		// the decision boundary: the flow's PNG must exist and carry a plot
		File png = new File(props.getPngFile());
		assertTrue(png.isFile(), "the decision boundary PNG must be written — "
				+ props.getPngFile());
		assertTrue(png.length() > 0, "the decision boundary PNG must not be empty");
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

		RMGraphCell mlr3 = newCell("m1", RModelComponent.TYPE_MODEL,
				RModelComponent.TYPE_MODEL_MLR3);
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

		RMGraphCell accuracy = newCell("ac1", REVComponent.TYPE_EVALUATION,
				RAccuracyComponent.TYPE_EVALUATION_ACCURACY);
		accuracy.getDataMap().put(REVComponent.ATTR_EVALUATION_LOG_FUNCTION,
				attr(REVComponent.ATTR_EVALUATION_LOG_FUNCTION, ">0.9"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_PRED,
				attr(RAccuracyComponent.ATTR_EVAL_PRED, "mlr3_pred"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_DATA,
				attr(RAccuracyComponent.ATTR_EVAL_REF_DATA, "iris"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_VAR,
				attr(RAccuracyComponent.ATTR_EVAL_REF_VAR, "Species"));

		RMGraphCell explanation = newCell("ex1", REXComponent.TYPE_EXPLANATION,
				REXComponent.TYPE_EXPLANATION_MODEL);
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_PRED,
				attr(RAccuracyComponent.ATTR_EVAL_PRED, "mlr3_pred"));
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_DATA,
				attr(RAccuracyComponent.ATTR_EVAL_REF_DATA, "iris"));
		explanation.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_VAR,
				attr(RAccuracyComponent.ATTR_EVAL_REF_VAR, "Species"));
		explanation.getDataMap().put(RModelComponent.ATTR_MODEL_VAR,
				attr(RModelComponent.ATTR_MODEL_VAR, "mlr3_learner"));

		cache.insert(new Object[] { data, mlr3, accuracy, explanation });

		RMGraphEdge e1 = newEdge(data, mlr3);
		RMGraphEdge e2 = newEdge(mlr3, accuracy);
		RMGraphEdge e3 = newEdge(accuracy, explanation);
		cache.insert(new Object[] { e1, e2, e3 });

		link(e1);
		link(e2);
		link(e3);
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
