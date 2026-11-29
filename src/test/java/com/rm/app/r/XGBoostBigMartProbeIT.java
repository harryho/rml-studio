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
import com.rm.app.r.component.data.RDataPrepareComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.evaluation.RXGBRMSEComponent;
import com.rm.app.r.component.model.RModelComponent;
import com.rm.app.r.component.model.RXGBComponent;
import com.rm.app.r.flow.RFlow;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;
import com.rm.app.validate.RMFlowValidator;

/**
 * The xgboost regressor on Big Mart: the data preparation, the model with
 * CV-selected rounds, the held-out RMSE row, and the stated outcome.
 *
 * <p>The flow: import(demo/data/BigMart/Train.csv) → dataModel.prepare →
 * model.xgb → evaluation.xgbrmse. The model splits the prepared frame, runs
 * the cross-validation to find the best round, trains, predicts the held-out
 * part, draws the variable importance, and states its numbers in the display
 * window.
 */
class XGBoostBigMartProbeIT {

	private static final int RECORDED_BEST_ROUNDS = 512;

	private static final double RECORDED_CV_RMSE = 1104.327;

	private static final double RECORDED_HOLDOUT_RMSE = 1080.447;

	private static final String RECORDED_TOP_FEATURE = "Item_MRP";

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for XGBoostBigMartProbeIT");
		assertNotNull(RMEngine.MAINRCONSOLE, "console for XGBoostBigMartProbeIT");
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
	@DisplayName("P-XGB — the xgboost flow trains with CV rounds and explains itself")
	void xgboostFlowRunsAndExplains() throws Exception {
		buildGuiEquivalentFlow();

		assertTrue(RMFlowValidator.isValidResearchFlow(RMAppContext.getGraph()),
				"the xgboost flow must validate — validator said: "
						+ com.rm.app.validate.RMFlowValidationMessage.getErrorMessage());

		StringBuilder cellKeys = new StringBuilder();
		for (Object o : (List) RMAppContext.activeRMFlows.get(0)) {
			cellKeys.append(((RMGraphCell) o).getKey()).append(" | ");
		}
		System.out.println("P-XGB walk cells: " + cellKeys);

		RFlow flow = (RFlow) buildRunnableFlows().get(0);
		RFlowProperties props = flow.getProperties();
		if (RMAppContext.cachePath == null) {
			RMAppContext.cachePath = RMAppContext.applicationPath + "/target/";
		}
		props.setPngFile(RMAppContext.cachePath + "xgb-bigmart-probe.png");
		List items = itemsOf(flow);
		StringBuilder itemKeys = new StringBuilder();
		for (Object o : items) {
			itemKeys.append(((RComponent) o).getKey()).append(" | ");
		}
		assertEquals(4, items.size(),
				"the flow must carry four items (import, prepare, xgb, rmse) — got: "
						+ itemKeys);

		runItemsManually(items, props);
		RMEngine.execute("dev.off()", false);

		// the pins: best rounds exact (deterministic given data, seed, params),
		// the RMSEs within 1.0 absolute (the CV is threaded; the last digits
		// vary between runs — 1.0 on a ~1100 RMSE is 0.09%)
		int bestRounds = RMEngine.R.eval("xgb_best_nrounds").asIntegers()[0];
		assertEquals(RECORDED_BEST_ROUNDS, bestRounds,
				"the CV-selected rounds (±0)");
		double cvRmse = RMEngine.R
				.eval("cv$evaluation_log$test_rmse_mean[xgb_best_nrounds]")
				.asDoubles()[0];
		assertEquals(RECORDED_CV_RMSE, cvRmse, 1.0,
				"the CV RMSE at the best round");
		double holdoutRmse = RMEngine.R
				.eval("xgb_holdout_rmse").asDoubles()[0];
		assertEquals(RECORDED_HOLDOUT_RMSE, holdoutRmse, 1.0,
				"the held-out RMSE");
		String topFeature = RMEngine.R.eval("as.character(xgb_imp$Feature[1])")
				.asString();
		assertEquals(RECORDED_TOP_FEATURE, topFeature,
				"the top importance variable");

		assertTrue(!TextWindow.info.isEmpty(),
				"the xgboost flow must fill the display window");
		String display = TextWindow.info.get(TextWindow.info.size() - 1);
		assertTrue(display.contains("Item_Outlet_Sales"),
				"the display must name the target — got: " + display);
		assertTrue(display.contains("512"), "the display states the best rounds");
		assertTrue(display.contains("Item_MRP"),
				"the display states the top variable — got: " + display);

		File png = new File(props.getPngFile());
		assertTrue(png.isFile() && png.length() > 0,
				"the variable importance PNG must be written — "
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
						"demo/data/BigMart/Train.csv"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME,
				attr(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME, "bigmart"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION,
				attr(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION, ","));

		RMGraphCell prepare = newCell("pp1", RDataComponent.TYPE_DATA_MODEL,
				RDataPrepareComponent.TYPE_DATA_MODEL_PREPARE);
		prepare.getDataMap().put(RDataPrepareComponent.ATTR_PREPARE_INPUT,
				attr(RDataPrepareComponent.ATTR_PREPARE_INPUT, "bigmart"));
		prepare.getDataMap().put(RDataPrepareComponent.ATTR_PREPARE_TARGET,
				attr(RDataPrepareComponent.ATTR_PREPARE_TARGET,
						"Item_Outlet_Sales"));
		prepare.getDataMap().put(RDataPrepareComponent.ATTR_PREPARE_OUTPUT,
				attr(RDataPrepareComponent.ATTR_PREPARE_OUTPUT, "data_prepared"));
		prepare.getDataMap().put(RDataPrepareComponent.ATTR_PREPARE_FEATURES,
				attr(RDataPrepareComponent.ATTR_PREPARE_FEATURES, "xgb_features"));

		RMGraphCell xgb = newCell("xg1", RModelComponent.TYPE_MODEL,
				RModelComponent.TYPE_MODEL_XGB);
		xgb.getDataMap().put(RXGBComponent.ATTR_XGB_PREPARED,
				attr(RXGBComponent.ATTR_XGB_PREPARED, "data_prepared"));
		xgb.getDataMap().put(RXGBComponent.ATTR_XGB_TARGET,
				attr(RXGBComponent.ATTR_XGB_TARGET, "Item_Outlet_Sales"));
		xgb.getDataMap().put(RXGBComponent.ATTR_XGB_FEATURES,
				attr(RXGBComponent.ATTR_XGB_FEATURES, "xgb_features"));
		xgb.getDataMap().put(RXGBComponent.ATTR_XGB_SEED,
				attr(RXGBComponent.ATTR_XGB_SEED, "42"));
		xgb.getDataMap().put(RXGBComponent.ATTR_XGB_ETA,
				attr(RXGBComponent.ATTR_XGB_ETA, "0.01"));
		xgb.getDataMap().put(RXGBComponent.ATTR_XGB_MAX_DEPTH,
				attr(RXGBComponent.ATTR_XGB_MAX_DEPTH, "6"));

		RMGraphCell rmse = newCell("rm1", REVComponent.TYPE_EVALUATION,
				RXGBRMSEComponent.TYPE_EVALUATION_XGB_RMSE);
		rmse.getDataMap().put(REVComponent.ATTR_EVALUATION_LOG_FUNCTION,
				attr(REVComponent.ATTR_EVALUATION_LOG_FUNCTION, "<1200"));
		rmse.getDataMap().put(RXGBRMSEComponent.ATTR_EVALUATION_XGB_PRED,
				attr(RXGBRMSEComponent.ATTR_EVALUATION_XGB_PRED, "xgb_pred"));
		rmse.getDataMap().put(RXGBRMSEComponent.ATTR_EVALUATION_XGB_TEST,
				attr(RXGBRMSEComponent.ATTR_EVALUATION_XGB_TEST, "xgb_test"));
		rmse.getDataMap().put(RXGBRMSEComponent.ATTR_EVALUATION_XGB_TARGET,
				attr(RXGBRMSEComponent.ATTR_EVALUATION_XGB_TARGET,
						"Item_Outlet_Sales"));

		cache.insert(new Object[] { data, prepare, xgb, rmse });

		RMGraphEdge e1 = newEdge(data, prepare);
		RMGraphEdge e2 = newEdge(prepare, xgb);
		RMGraphEdge e3 = newEdge(xgb, rmse);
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
