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
import com.rm.app.r.component.data.RKerasPrepComponent;
import com.rm.app.r.component.data.RKerasSplitComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.evaluation.RKerasEvaluateComponent;
import com.rm.app.r.component.model.RKerasModelComponent;
import com.rm.app.r.component.model.RModelComponent;
import com.rm.app.r.flow.RFlow;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;
import com.rm.app.validate.RMFlowValidator;

/**
 * The keras regression MLP on the pinned abalone file: preparation → split →
 * model → evaluate, run through the engine facade, with the regression
 * metrics thresholded and stated in the display window.
 *
 * <p>SLOW SUITE: this row trains a real network (about a minute with the
 * backend) and is excluded from the primary gate by its name (failsafe's
 * includes match the probe-pattern files only); run it explicitly with
 * {@code -Dit.test=KerasAbaloneIT}.
 *
 * <p>Environment duty: RETICULATE_PYTHON must point at the TF virtual
 * environment before the Rserve session spawns — set in ensureBridge before
 * the engine starts, so the R process inherits it.
 */
class KerasAbaloneIT {

	private static final int RECORDED_TRAIN_ROWS = 3341;
	private static final int RECORDED_TEST_ROWS = 836;

	/** The recorded metrics of the first green run (2026-12-01). */
	private static final double RECORDED_MSE = 4.528355;
	private static final double RECORDED_MAE = 1.578402;
	private static final double RECORDED_MAPE = 16.27769;
	private static final double RECORDED_RMSE = 2.127993;

	/** Real-data regression moves with the optimizer's thread scheduling. */
	private static final double TOLERANCE = 0.05;

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for KerasAbaloneIT");
		assertNotNull(RMEngine.MAINRCONSOLE, "console for KerasAbaloneIT");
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
	@DisplayName("P-KERAS-ABALONE — the keras regression MLP trains, evaluates and states the result")
	void kerasRegressionRunsAndExplains() throws Exception {
		buildGuiEquivalentFlow();

		assertTrue(RMFlowValidator.isValidResearchFlow(RMAppContext.getGraph()),
				"the abalone flow must validate — validator said: "
						+ com.rm.app.validate.RMFlowValidationMessage.getErrorMessage());

		RFlow flow = (RFlow) buildRunnableFlows().get(0);
		RFlowProperties props = flow.getProperties();
		if (RMAppContext.cachePath == null) {
			RMAppContext.cachePath = RMAppContext.applicationPath + "/target/";
		}
		props.setPngFile(RMAppContext.cachePath + "keras-abalone-probe.png");
		List items = itemsOf(flow);
		assertEquals(4, items.size(),
				"the flow must carry four items (preparation, split, model, evaluate)");

		runItemsManually(items, props);
		RMEngine.execute("dev.off()", false);

		double trainRows = RMEngine.R.eval("nrow(X_train)").asDoubles()[0];
		double testRows = RMEngine.R.eval("nrow(X_test)").asDoubles()[0];
		assertEquals(RECORDED_TRAIN_ROWS, (int) trainRows, "the training rows");
		assertEquals(RECORDED_TEST_ROWS, (int) testRows, "the test rows");

		double mse = RMEngine.R.eval("as.numeric(keras_eval$loss)").asDoubles()[0];
		double mae = RMEngine.R.eval("as.numeric(keras_eval$mae)").asDoubles()[0];
		double mape = RMEngine.R.eval("as.numeric(keras_eval$mape)").asDoubles()[0];
		double rmse = Math.sqrt(mse);

		assertTrue(within(mse, RECORDED_MSE), "the MSE must sit within "
				+ TOLERANCE + " of the recorded value — got " + mse);
		assertTrue(within(mae, RECORDED_MAE), "the MAE must sit within "
				+ TOLERANCE + " of the recorded value — got " + mae);
		assertTrue(within(mape, RECORDED_MAPE), "the MAPE must sit within "
				+ TOLERANCE + " of the recorded value — got " + mape);
		assertTrue(within(rmse, RECORDED_RMSE), "the RMSE must sit within "
				+ TOLERANCE + " of the recorded value — got " + rmse);

		// the training history must carry a value per epoch — the keras3
		// history object keeps them under $metrics
		double epochs = RMEngine.R
				.eval("length(as.numeric(history$metrics$loss))").asDoubles()[0];
		assertEquals(50, (int) epochs, "the history must carry one loss per epoch");

		assertTrue(!TextWindow.info.isEmpty(),
				"the abalone flow must fill the display window");
		String display = TextWindow.info.get(TextWindow.info.size() - 1);
		assertTrue(display.contains("MSE:"), "the display states the MSE");
		assertTrue(display.contains("MAE:"), "the display states the MAE");
		assertTrue(display.contains("MAPE:"), "the display states the MAPE");
		assertTrue(display.contains("RMSE:"), "the display states the RMSE");

		File png = new File(props.getPngFile());
		assertTrue(png.isFile() && png.length() > 0,
				"the training history PNG must be written — " + props.getPngFile());

		System.out.println("P-KERAS-ABALONE result: mse=" + mse + " mae=" + mae
				+ " mape=" + mape + " rmse=" + rmse);
	}

	private static boolean within(double measured, double recorded) {
		return Math.abs(measured - recorded) <= Math.abs(recorded) * TOLERANCE;
	}

	private static void buildGuiEquivalentFlow() {
		bootstrapGraph();
		GraphLayoutCache cache = RMAppContext.getGraph().getGraphLayoutCache();

		RMGraphCell prep = newCell("kp1", RDataComponent.TYPE_DATA_MODEL,
				RKerasPrepComponent.TYPE_DATA_MODEL_KERASPREP);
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

		RMGraphCell split = newCell("ks1", RDataComponent.TYPE_DATA_MODEL,
				RKerasSplitComponent.TYPE_DATA_MODEL_KERASSPLIT);
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_INPUT,
				attr(RKerasSplitComponent.ATTR_KS_INPUT, "abalone"));
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_TARGET,
				attr(RKerasSplitComponent.ATTR_KS_TARGET, "Rings"));
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_RATIO,
				attr(RKerasSplitComponent.ATTR_KS_RATIO, "0.8"));
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_SEED,
				attr(RKerasSplitComponent.ATTR_KS_SEED, "42"));

		RMGraphCell model = newCell("km1", RModelComponent.TYPE_MODEL,
				RKerasModelComponent.TYPE_MODEL_KERAS);
		model.getDataMap().put(RKerasModelComponent.ATTR_KM_HIDDEN,
				attr(RKerasModelComponent.ATTR_KM_HIDDEN, "256,256"));
		model.getDataMap().put(RKerasModelComponent.ATTR_KM_LEARNING_RATE,
				attr(RKerasModelComponent.ATTR_KM_LEARNING_RATE, "0.001"));
		model.getDataMap().put(RKerasModelComponent.ATTR_KM_EPOCHS,
				attr(RKerasModelComponent.ATTR_KM_EPOCHS, "50"));
		model.getDataMap().put(RKerasModelComponent.ATTR_KM_BATCH_SIZE,
				attr(RKerasModelComponent.ATTR_KM_BATCH_SIZE, "64"));
		model.getDataMap().put(RKerasModelComponent.ATTR_KM_TASK,
				attr(RKerasModelComponent.ATTR_KM_TASK, "regression"));
		model.getDataMap().put(RKerasModelComponent.ATTR_KM_BATCHNORM,
				attr(RKerasModelComponent.ATTR_KM_BATCHNORM, "true"));
		model.getDataMap().put(RKerasModelComponent.ATTR_KM_DROPOUT,
				attr(RKerasModelComponent.ATTR_KM_DROPOUT, "0.3"));

		RMGraphCell evaluate = newCell("ke1", REVComponent.TYPE_EVALUATION,
				RKerasEvaluateComponent.TYPE_EVALUATION_KERAS_ACC);
		evaluate.getDataMap().put(
				RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_ACC_EXPRESS,
				attr(RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_ACC_EXPRESS,
						"<2.5"));
		evaluate.getDataMap().put(RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_TASK,
				attr(RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_TASK,
						"regression"));

		cache.insert(new Object[] { prep, split, model, evaluate });

		RMGraphEdge e1 = newEdge(prep, split);
		RMGraphEdge e2 = newEdge(split, model);
		RMGraphEdge e3 = newEdge(model, evaluate);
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
				echo = RMEngine.executeAndWaitReturn(cmd, 300_000L, false);
				if (echo == null) {
					echo = "";
				}
				if (RFlow.hasError(echo)) {
					fail("component errored (hasError): key="
							+ item.getKey() + "\ncmd=" + cmd + "\necho=" + echo);
				}
			}
			System.out.println("P-KERAS-ABALONE item " + item.getKey()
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
