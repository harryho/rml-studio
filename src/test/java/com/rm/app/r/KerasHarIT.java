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
import com.rm.app.r.component.data.RSeqReshapeComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.evaluation.RKerasConfusionComponent;
import com.rm.app.r.component.model.RKerasLSTMComponent;
import com.rm.app.r.component.model.RModelComponent;
import com.rm.app.r.flow.RFlow;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;
import com.rm.app.validate.RMFlowValidator;

/**
 * The keras LSTM on the pinned UCI HAR windows: reshaping → LSTM →
 * confusion, run through the engine facade, with the accuracy thresholded and
 * the confusion table stated in the display window.
 *
 * <p>SLOW SUITE: this row reads the pinned window files and trains a real
 * network (about three minutes with the backend) and is excluded from the
 * primary gate by its name; run it explicitly with
 * {@code -Dit.test=KerasHarIT}.
 *
 * <p>Environment duty: RETICULATE_PYTHON must point at the TF virtual
 * environment before the Rserve session spawns — the reshaping cell sets it
 * before keras3 loads.
 */
class KerasHarIT {

	private static final int RECORDED_TRAIN_WINDOWS = 7352;
	private static final int RECORDED_TEST_WINDOWS = 2947;

	/** The recorded metrics of the first green run (2026-12-01). */
	private static final double RECORDED_ACCURACY = 0.885646420088225;

	private static final int[] RECORDED_ROW_SUMS = { 496, 471, 420, 491, 532, 537 };

	/** LSTM CPU training moves with the optimizer's thread scheduling. */
	private static final double TOLERANCE = 0.01;

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for KerasHarIT");
		assertNotNull(RMEngine.MAINRCONSOLE, "console for KerasHarIT");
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
	@DisplayName("P-KERAS-HAR — the keras LSTM trains, scores and states the confusion")
	void kerasLstmRunsAndExplains() throws Exception {
		buildGuiEquivalentFlow();

		assertTrue(RMFlowValidator.isValidResearchFlow(RMAppContext.getGraph()),
				"the HAR flow must validate — validator said: "
						+ com.rm.app.validate.RMFlowValidationMessage.getErrorMessage());

		RFlow flow = (RFlow) buildRunnableFlows().get(0);
		RFlowProperties props = flow.getProperties();
		if (RMAppContext.cachePath == null) {
			RMAppContext.cachePath = RMAppContext.applicationPath + "/target/";
		}
		props.setPngFile(RMAppContext.cachePath + "keras-har-probe.png");
		List items = itemsOf(flow);
		assertEquals(3, items.size(),
				"the flow must carry three items (reshaping, lstm, confusion)");

		runItemsManually(items, props);
		RMEngine.execute("dev.off()", false);

		double trainWindows = RMEngine.R.eval("length(y_train)").asDoubles()[0];
		double testWindows = RMEngine.R.eval("length(y_test)").asDoubles()[0];
		assertEquals(RECORDED_TRAIN_WINDOWS, (int) trainWindows,
				"the training windows");
		assertEquals(RECORDED_TEST_WINDOWS, (int) testWindows, "the test windows");

		double accuracy = RMEngine.R.eval("as.numeric(har_acc)").asDoubles()[0];
		assertTrue(Math.abs(accuracy - RECORDED_ACCURACY) <= TOLERANCE,
				"the held-out accuracy must sit within " + TOLERANCE
						+ " of the recorded value — got " + accuracy);

		double[] rowSums = RMEngine.R.eval("as.numeric(rowSums(har_cm))")
				.asDoubles();
		assertEquals(RECORDED_ROW_SUMS.length, rowSums.length,
				"the confusion table's rows");
		for (int i = 0; i < RECORDED_ROW_SUMS.length; i++) {
			assertEquals(RECORDED_ROW_SUMS[i], (int) rowSums[i],
					"the confusion table's row " + (i + 1));
		}

		assertTrue(!TextWindow.info.isEmpty(),
				"the HAR flow must fill the display window");
		String display = TextWindow.info.get(TextWindow.info.size() - 1);
		assertTrue(display.contains("Accuracy:"), "the display states the accuracy");
		assertTrue(display.contains("Confusion matrix"),
				"the display states the confusion table");
		assertTrue(display.contains("2610 of 2947 correct"),
				"the display states the correct count — got: " + display);

		File png = new File(props.getPngFile());
		assertTrue(png.isFile() && png.length() > 0,
				"the confusion heatmap PNG must be written — " + props.getPngFile());

		System.out.println("P-KERAS-HAR result: accuracy=" + accuracy);
	}

	private static void buildGuiEquivalentFlow() {
		bootstrapGraph();
		GraphLayoutCache cache = RMAppContext.getGraph().getGraphLayoutCache();

		RMGraphCell reshape = newCell("sr1", RDataComponent.TYPE_DATA_MODEL,
				RSeqReshapeComponent.TYPE_DATA_MODEL_SEQRESHAPE);
		reshape.getDataMap().put(RSeqReshapeComponent.ATTR_SR_ROOT,
				attr(RSeqReshapeComponent.ATTR_SR_ROOT,
						"demo/data/UCI HAR Dataset"));
		reshape.getDataMap().put(RSeqReshapeComponent.ATTR_SR_WINDOW,
				attr(RSeqReshapeComponent.ATTR_SR_WINDOW, "128"));
		reshape.getDataMap().put(RSeqReshapeComponent.ATTR_SR_AXES,
				attr(RSeqReshapeComponent.ATTR_SR_AXES, "9"));
		reshape.getDataMap().put(RSeqReshapeComponent.ATTR_SR_CLASSES,
				attr(RSeqReshapeComponent.ATTR_SR_CLASSES, "6"));

		RMGraphCell lstm = newCell("kl1", RModelComponent.TYPE_MODEL,
				RKerasLSTMComponent.TYPE_MODEL_KERASLSTM);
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

		RMGraphCell confusion = newCell("kc1", REVComponent.TYPE_EVALUATION,
				RKerasConfusionComponent.TYPE_EVALUATION_KERAS_CONFUSION);
		confusion.getDataMap().put(
				RKerasConfusionComponent.ATTR_EVALUATION_KERAS_CONF_EXPRESS,
				attr(RKerasConfusionComponent.ATTR_EVALUATION_KERAS_CONF_EXPRESS,
						">0.85"));

		cache.insert(new Object[] { reshape, lstm, confusion });

		RMGraphEdge e1 = newEdge(reshape, lstm);
		RMGraphEdge e2 = newEdge(lstm, confusion);
		cache.insert(new Object[] { e1, e2 });

		link(e1);
		link(e2);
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
				echo = RMEngine.executeAndWaitReturn(cmd, 900_000L, false);
				if (echo == null) {
					echo = "";
				}
				if (RFlow.hasError(echo)) {
					fail("component errored (hasError): key="
							+ item.getKey() + "\ncmd=" + cmd + "\necho=" + echo);
				}
			}
			System.out.println("P-KERAS-HAR item " + item.getKey()
					+ " echo==BEGIN==\n" + echo + "\n==END==");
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
