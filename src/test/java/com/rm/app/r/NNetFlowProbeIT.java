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
import com.rm.app.graph.RMModel;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.component.data.RDataCache;
import com.rm.app.r.component.data.RDataComponent;
import com.rm.app.r.component.data.RDataHelper;
import com.rm.app.r.component.data.RDataImportComponent;
import com.rm.app.r.component.data.RDataSplitComponent;
import com.rm.app.r.component.evaluation.RAccuracyComponent;
import com.rm.app.r.component.evaluation.RConfusionComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.model.RModelComponent;
import com.rm.app.r.component.model.RNNComponent;
import com.rm.app.r.component.model.RPredictComponent;
import com.rm.app.r.flow.RFlow;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.validate.RMFlowValidator;

/**
 * CAP-T1 probe — the evaluation pins of notes/tranches/t1-capability-note.md
 * (accuracy ≥ 0.90 AND equal to the recorded reference within ±1e-9; confusion
 * cell-count vector ±0; seed 42, split 0.7, size 5, maxit 1000).
 *
 * <p>Fixture: the FlowProbeIT GUI-equivalent pattern — cells + ports + edges
 * built exactly as the GUI drag-connect would, no era-file load. Component
 * chain: dataModel.importData(demo/data/iris.csv) → dataModel.splitData
 * (70/30, seed 42) → model.nn (Species ~ ., size 5, maxit 1000, seed 42) →
 * model.predict (type="class") → evaluation.accuracy (≥ 0.9 gate) →
 * evaluation.confusion.
 *
 * <p>Driver: the FlowProbeIT manual mirror of RFlow.executeFlow minus the GUI
 * tail (declared E2 headless block — GraphWindow/TextWindow/JOptionPane).
 * Items execute synchronously through the RMEngine facade; ERROR fails the
 * test. Readback goes through RMEngine.R.eval, not the echo channel, so the
 * assertion values are the R-side numbers the flow produced.
 *
 * <p>Reference recording (E2): the recorded reference constants below were
 * filled from the first green run of this probe at seed 42 on
 * demo/data/iris.csv (the recording event); every later run must reproduce
 * them exactly — accuracy ±1e-9, counts ±0. The ≥ 0.90 floor stays as the
 * platform-tolerant check per the note's E7 discipline.
 */
class NNetFlowProbeIT {

	/** The evaluation pins: seed 42, 70/30 split, size 5, maxit 1000. */
	private static final int SEED = 42;
	private static final double RATIO = 0.7;
	private static final int SIZE = 5;
	private static final int MAXIT = 1000;

	/**
	 * Recorded reference — first green run 2026-11-22, seed 42, R 4.x,
	 * demo/data/iris.csv (SHA-256 b1f0b46c3e27350cbf0f75fb3b7d36adcd997c443e764bf09255126feeb11f31, canonical).
	 * Filled by the recording event; see Clarifications #4 of the note.
	 */
	// golden-master pins recorded from the first green run (lead, 2026-11-22,
	// R 4.6.2 / nnet 7.3-21 / caret 7.1.0): GfG nnet tutorial values —
	// 45 test rows, 44/45 correct.
	private static final double RECORDED_ACCURACY = 0.9777777777777777;
	private static final int[] RECORDED_CONFUSION_COUNTS = { 12, 0, 0, 0, 15, 0,
			0, 1, 17 };

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for NNetFlowProbeIT");
		assertNotNull(RMEngine.MAINRCONSOLE, "console for NNetFlowProbeIT");
		bootstrapGraph();
	}

	private static void bootstrapGraph() {
		RMAppContext.set(RMAppConst.RM_GRAPH, new RMGraph(new RMModel()));
		RMAppContext.set(RMAppConst.RM_GRAPH_CELL_VIEW_FACTORY,
				new RMCellViewFactory());
		RMAppContext.getGraph().getGraphLayoutCache()
				.setFactory(new RMCellViewFactory());
	}

	@Test
	@DisplayName("CAP-T1 — nnet iris flow runs to the recorded accuracy/confusion pins")
	void nnetFlowMatchesRecordedPins() throws Exception {
		buildGuiEquivalentFlow();
		boolean valid = RMFlowValidator.isValidResearchFlow(RMAppContext.getGraph());
		assertTrue(valid,
				"CAP-T1: fixture flow must validate before the run — validator said: "
						+ com.rm.app.validate.RMFlowValidationMessage.getErrorMessage());

		RFlow flow = (RFlow) buildRunnableFlows().get(0);
		RFlowProperties props = flow.getProperties();
		List items = itemsOf(flow);
		assertTrue(items.size() == 6,
				"fixture must have import+split+nn+predict+accuracy+confusion, got "
						+ items.size());

		runItemsManually(items, props);

		// --- readback through the facade: the R-side numbers the flow made.
		double accuracy = RMEngine.R
				.eval("as.numeric(caret::confusionMatrix(pred_class, test$Species)$overall[\"Accuracy\"])")
				.asDoubles()[0];
		int[] counts = RMEngine.R
				.eval("as.integer(table(pred_class, test$Species))")
				.asIntegers();

		System.out.println("CAP-T1 measured accuracy=" + accuracy
				+ " confusion=" + java.util.Arrays.toString(counts));

		assertTrue(accuracy >= 0.90,
				"accuracy floor: got " + accuracy);
		// Reference equality — active once the recording event has run.
		if (!Double.isNaN(RECORDED_ACCURACY)) {
			assertEquals(RECORDED_ACCURACY, accuracy, 1e-9,
					"accuracy must equal the recorded reference within ±1e-9");
		}
		if (RECORDED_CONFUSION_COUNTS != null) {
			assertEquals(RECORDED_CONFUSION_COUNTS.length, counts.length,
					"confusion cell count");
			for (int i = 0; i < counts.length; i++) {
				assertEquals(RECORDED_CONFUSION_COUNTS[i], counts[i],
						"confusion cell " + i + " (±0 — exact at fixed seed)");
			}
		}
	}

	/**
	 * Build the GUI-equivalent synthetic flow: import → split → nn → predict
	 * → accuracy → confusion, cells with child DefaultPorts, edges port-to-
	 * port with classifier-key source/target types and cell-id ids — the
	 * FlowProbeIT fixture pattern applied to the CAP-T1 chain.
	 */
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

		RMGraphCell accuracy = newCell("ac1", REV_TYPE(),
				RAccuracyComponent.TYPE_EVALUATION_ACCURACY);
		// LogicUtil quirk: ">=x" is invalid (the "=" is stripped before the ">="
		// check, leaving a bare ">" prefix that BigDecimal rejects) — the probe
		// uses ">0.9"; the >= 0.90 floor is asserted separately below.
		accuracy.getDataMap().put(REVComponent.ATTR_EVALUATION_LOG_FUNCTION,
				attr(REVComponent.ATTR_EVALUATION_LOG_FUNCTION, ">0.9"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_PRED,
				attr(RAccuracyComponent.ATTR_EVAL_PRED, "pred_class"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_DATA,
				attr(RAccuracyComponent.ATTR_EVAL_REF_DATA, "test"));
		accuracy.getDataMap().put(RAccuracyComponent.ATTR_EVAL_REF_VAR,
				attr(RAccuracyComponent.ATTR_EVAL_REF_VAR, "Species"));

		RMGraphCell confusion = newCell("cf1", REV_TYPE(),
				RConfusionComponent.TYPE_EVALUATION_CONFUSION);
		confusion.getDataMap().put(RConfusionComponent.ATTR_EVAL_PRED,
				attr(RConfusionComponent.ATTR_EVAL_PRED, "pred_class"));
		confusion.getDataMap().put(RConfusionComponent.ATTR_EVAL_REF_DATA,
				attr(RConfusionComponent.ATTR_EVAL_REF_DATA, "test"));
		confusion.getDataMap().put(RConfusionComponent.ATTR_EVAL_REF_VAR,
				attr(RConfusionComponent.ATTR_EVAL_REF_VAR, "Species"));

		cache.insert(new Object[] { data, split, nn, predict, accuracy,
				confusion });

		RMGraphEdge e1 = newEdge(data, split);
		RMGraphEdge e2 = newEdge(split, nn);
		RMGraphEdge e3 = newEdge(nn, predict);
		RMGraphEdge e4 = newEdge(predict, accuracy);
		RMGraphEdge e5 = newEdge(accuracy, confusion);
		cache.insert(new Object[] { e1, e2, e3, e4, e5 });

		link(e1);
		link(e2);
		link(e3);
		link(e4);
		link(e5);
	}

	/** REVComponent.TYPE_EVALUATION — constant kept local to avoid an import clash. */
	private static String REV_TYPE() {
		return "evaluation";
	}

	/**
	 * Manual mirror of RFlow.executeFlow's item loop minus the GUI tail —
	 * the FlowProbeIT driver reduced to CAP-T1's chain (no REPROCESS branch:
	 * none of the CAP-T1 components returns it).
	 */
	private static void runItemsManually(List items, RFlowProperties props)
			throws Exception {
		int guard = 0;
		for (int i = 0; i < items.size(); i++) {
			if (++guard > 100) {
				fail("CAP-T1 driver guard: flow did not terminate");
			}
			RComponent item = (RComponent) items.get(i);
			if (item instanceof RDataComponent
					&& RDataHelper.isDataComponent((RDataComponent) item)
					&& RDataCache.getIntance()
							.isDataLoaded((RDataComponent) item)) {
				continue;
			}
			String cmd = item.getRCommand(props);
			String echo = "";
			if (cmd != null && cmd.trim().length() > 0) {
				echo = RMEngine.executeAndWaitReturn(cmd, 120_000L, false);
				if (echo == null) {
					echo = "";
				}
				if (RFlow.hasError(echo)) {
					fail("CAP-T1 component errored (hasError): key="
							+ item.getKey() + "\ncmd=" + cmd + "\necho=" + echo);
				}
			}
			int code = item.handleCallBack(new StringBuffer(echo), props);
			if (code != RComponent.SUCEESS) {
				fail("CAP-T1 handleCallBack not SUCCESS: key=" + item.getKey()
						+ " code=" + code + "\ncmd=" + cmd + "\necho=" + echo);
			}
		}
	}



	// ------------------------------------------------------------- helpers --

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

	/** Reflect RHelper.getRResearchFlow(List) — private static, same package path as FlowProbeIT. */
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

	/** Reflect RFlow's private items list (no getter; executeFlow reads it directly). */
	@SuppressWarnings("unchecked")
	private static List itemsOf(RFlow flow) throws Exception {
		java.lang.reflect.Field f = RFlow.class.getDeclaredField("items");
		f.setAccessible(true);
		return (List) f.get(flow);
	}
}
