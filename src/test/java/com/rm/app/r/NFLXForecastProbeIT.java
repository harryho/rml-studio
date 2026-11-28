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
import com.rm.app.r.component.data.RTSBuildComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.evaluation.RForecastAccuracyComponent;
import com.rm.app.r.component.model.RARIMAComponent;
import com.rm.app.r.component.model.RModelComponent;
import com.rm.app.r.flow.RFlow;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;
import com.rm.app.r.RMEngine;
import com.rm.app.validate.RMFlowValidator;

/**
 * The ARIMA forecast on the NFLX close series: the time series is built, the
 * chronological 80/20 split selects the training part, the auto-selected
 * ARIMA forecasts seven days, and the stated outcome is the test-set accuracy
 * table with the model's order.
 *
 * <p>The flow: import(demo/data/NFLX.csv) → dataModel.tsbuild → model.arima
 * → evaluation.fcastacc.
 */
class NFLXForecastProbeIT {

	private static final String RECORDED_ORDER = "5,2,0";

	private static final String RECORDED_ME = "0.5435252078";
	private static final String RECORDED_RMSE = "0.6871816394";
	private static final String RECORDED_MAE = "0.5500606123";
	private static final String RECORDED_MAPE = "2.0232049002";

	private static final int RECORDED_CUT = 4151;
	private static final int RECORDED_TEST_POINTS = 1038;
	private static final int HORIZON = 7;

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for NFLXForecastProbeIT");
		assertNotNull(RMEngine.MAINRCONSOLE, "console for NFLXForecastProbeIT");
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
	@DisplayName("P-TS — the ARIMA forecast states its accuracy table and order")
	void arimaForecastRunsAndExplains() throws Exception {
		buildGuiEquivalentFlow();

		assertTrue(RMFlowValidator.isValidResearchFlow(RMAppContext.getGraph()),
				"the arima flow must validate — validator said: "
						+ com.rm.app.validate.RMFlowValidationMessage.getErrorMessage());

		RFlow flow = (RFlow) buildRunnableFlows().get(0);
		RFlowProperties props = flow.getProperties();
		if (RMAppContext.cachePath == null) {
			RMAppContext.cachePath = RMAppContext.applicationPath + "/target/";
		}
		props.setPngFile(RMAppContext.cachePath + "nflx-forecast-probe.png");
		List items = itemsOf(flow);
		assertEquals(4, items.size(),
				"the flow must carry four items (import, tsbuild, arima, fcastacc)");

		runItemsManually(items, props);
		RMEngine.execute("dev.off()", false);

		// the pins: the order and the accuracy table are deterministic given
		// the pinned series and the split
		String order = RMEngine.R.eval("nflx_order").asString();
		assertEquals(RECORDED_ORDER, order, "the auto-selected order (±0)");
		int fcRows = RMEngine.R.eval("length(nflx_fc$mean)").asIntegers()[0];
		assertEquals(HORIZON, fcRows, "the forecast horizon (±0)");
		int cut = RMEngine.R.eval("fcast_cut").asIntegers()[0];
		assertEquals(RECORDED_CUT, cut, "the chronological cut (±0)");
		int testPoints = RMEngine.R.eval("length(fcast_test)").asIntegers()[0];
		assertEquals(RECORDED_TEST_POINTS, testPoints, "the held-out points (±0)");

		// the display must state the recorded table
		assertTrue(!TextWindow.info.isEmpty(),
				"the arima flow must fill the display window");
		String display = TextWindow.info.get(TextWindow.info.size() - 1);
		assertTrue(display.contains("(p, d, q): " + RECORDED_ORDER),
				"the display states the order — got: " + display);
		assertTrue(display.contains(RECORDED_ME), "the display states ME");
		assertTrue(display.contains(RECORDED_RMSE), "the display states RMSE");
		assertTrue(display.contains(RECORDED_MAE), "the display states MAE");
		assertTrue(display.contains(RECORDED_MAPE), "the display states MAPE");
		assertTrue(display.contains(RECORDED_CUT + " train"),
				"the display states the split — got: " + display);

		File png = new File(props.getPngFile());
		assertTrue(png.isFile() && png.length() > 0,
				"the forecast plot PNG must be written — " + props.getPngFile());
	}

	/** The most recent marker payload in the console echo, split on the separator. */
	private static String[] lastPayload() {
		String str = RMEngine.MAINRCONSOLE.callBackMessage.toString();
		int marker = str.lastIndexOf("RMLS|");
		if (marker < 0) {
			return new String[0];
		}
		String payload = str.substring(marker + "RMLS|".length());
		int newline = payload.indexOf('\n');
		if (newline >= 0) {
			payload = payload.substring(0, newline);
		}
		return payload.trim().split("\\|");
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
						"demo/data/NFLX.csv"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME,
				attr(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME, "nflx"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION,
				attr(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION, ","));

		RMGraphCell tsbuild = newCell("tb1", RDataComponent.TYPE_DATA_MODEL,
				RTSBuildComponent.TYPE_DATA_MODEL_TSBUILD);
		tsbuild.getDataMap().put(RTSBuildComponent.ATTR_TSBUILD_INPUT,
				attr(RTSBuildComponent.ATTR_TSBUILD_INPUT, "nflx"));
		tsbuild.getDataMap().put(RTSBuildComponent.ATTR_TSBUILD_DATE,
				attr(RTSBuildComponent.ATTR_TSBUILD_DATE, "Date"));
		tsbuild.getDataMap().put(RTSBuildComponent.ATTR_TSBUILD_PRICE,
				attr(RTSBuildComponent.ATTR_TSBUILD_PRICE, "Close"));
		tsbuild.getDataMap().put(RTSBuildComponent.ATTR_TSBUILD_OUTPUT,
				attr(RTSBuildComponent.ATTR_TSBUILD_OUTPUT, "nflx_close"));

		RMGraphCell arima = newCell("ar1", RModelComponent.TYPE_MODEL,
				RModelComponent.TYPE_MODEL_ARIMA);
		arima.getDataMap().put(RARIMAComponent.ATTR_ARIMA_SERIES,
				attr(RARIMAComponent.ATTR_ARIMA_SERIES, "nflx_close"));
		arima.getDataMap().put(RARIMAComponent.ATTR_ARIMA_RATIO,
				attr(RARIMAComponent.ATTR_ARIMA_RATIO, "0.8"));
		arima.getDataMap().put(RARIMAComponent.ATTR_ARIMA_HORIZON,
				attr(RARIMAComponent.ATTR_ARIMA_HORIZON, String.valueOf(HORIZON)));

		RMGraphCell facc = newCell("fa1", REVComponent.TYPE_EVALUATION,
				RForecastAccuracyComponent.TYPE_EVALUATION_FCAST_ACC);
		facc.getDataMap().put(RForecastAccuracyComponent.ATTR_FCAST_SERIES,
				attr(RForecastAccuracyComponent.ATTR_FCAST_SERIES, "nflx_close"));
		facc.getDataMap().put(RForecastAccuracyComponent.ATTR_FCAST_RATIO,
				attr(RForecastAccuracyComponent.ATTR_FCAST_RATIO, "0.8"));
		facc.getDataMap().put(RForecastAccuracyComponent.ATTR_FCAST_HORIZON,
				attr(RForecastAccuracyComponent.ATTR_FCAST_HORIZON, String.valueOf(HORIZON)));
		facc.getDataMap().put(REVComponent.ATTR_EVALUATION_LOG_FUNCTION,
				attr(REVComponent.ATTR_EVALUATION_LOG_FUNCTION, "<1"));

		cache.insert(new Object[] { data, tsbuild, arima, facc });

		RMGraphEdge e1 = newEdge(data, tsbuild);
		RMGraphEdge e2 = newEdge(tsbuild, arima);
		RMGraphEdge e3 = newEdge(arima, facc);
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
