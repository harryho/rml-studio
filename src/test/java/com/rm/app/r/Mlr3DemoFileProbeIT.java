package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.rm.app.RMAppConst;
import com.rm.app.RMAppContext;
import com.rm.app.graph.RMCellViewFactory;
import com.rm.app.graph.RMGraph;
import com.rm.app.graph.RMModel;
import com.rm.app.io.RMXMLLoader;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlow;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;
import com.rm.app.validate.RMFlowValidator;

/**
 * The shipped mlr3 demo flow file, opened through the product loader and run:
 * the file the demo catalogue names must train, score, plot and explain.
 */
class Mlr3DemoFileProbeIT {

	private static final String FLOW = "demo/flows/mlr3-iris.rmls";

	private static final double RECORDED_ACCURACY = 0.973333333333333;

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for Mlr3DemoFileProbeIT");
		assertNotNull(RMEngine.MAINRCONSOLE, "console for Mlr3DemoFileProbeIT");
		RMAppContext.set(RMAppConst.RM_GRAPH, new RMGraph(new RMModel()));
		RMAppContext.set(RMAppConst.RM_GRAPH_CELL_VIEW_FACTORY,
				new RMCellViewFactory());
		RMAppContext.getGraph().getGraphLayoutCache()
				.setFactory(new RMCellViewFactory());
		if (RMAppContext.cachePath == null) {
			RMAppContext.cachePath = RMAppContext.applicationPath + "/target/";
		}
		TextWindow.info.clear();
	}

	@Test
	@DisplayName("P-MLR3FILE — the shipped mlr3 demo file runs and explains itself")
	void shippedMlr3FileRunsAndExplains() throws Exception {
		assertTrue(RMXMLLoader.loadXML(FLOW), "the product loader must open " + FLOW);
		assertTrue(RMFlowValidator.isValidResearchFlow(RMAppContext.getGraph()),
				"the shipped mlr3 flow must validate — validator said: "
						+ com.rm.app.validate.RMFlowValidationMessage.getErrorMessage());

		RFlow flow = (RFlow) buildRunnableFlows().get(0);
		RFlowProperties props = flow.getProperties();
		props.setPngFile(RMAppContext.cachePath + "mlr3-iris-file-probe.png");
		List items = itemsOf(flow);
		assertEquals(4, items.size(),
				"the shipped mlr3 flow carries four items (import, mlr3, accuracy, explanation)");

		for (int i = 0; i < items.size(); i++) {
			RComponent item = (RComponent) items.get(i);
			String cmd = item.getRCommand(props);
			String echo = "";
			if (cmd != null && cmd.trim().length() > 0) {
				echo = RMEngine.executeAndWaitReturn(cmd, 120_000L, false);
				if (echo == null) {
					echo = "";
				}
				if (RFlow.hasError(echo)) {
					throw new IllegalStateException("component errored: key="
							+ item.getKey() + "\ncmd=" + cmd + "\necho=" + echo);
				}
			}
			int code = item.handleCallBack(new StringBuffer(echo), props);
			assertEquals(RComponent.SUCEESS, code,
					"every item must succeed — key=" + item.getKey());
		}
		RMEngine.execute("dev.off()", false);

		double accuracy = RMEngine.R
				.eval("as.numeric(caret::confusionMatrix(mlr3_pred, iris$Species)$overall[['Accuracy']])")
				.asDoubles()[0];
		assertEquals(RECORDED_ACCURACY, accuracy, 1e-6,
				"the shipped flow must reach the recorded accuracy");

		assertTrue(!TextWindow.info.isEmpty(),
				"the shipped mlr3 flow must fill the display window");
		String display = TextWindow.info.get(TextWindow.info.size() - 1);
		assertTrue(display.contains("146 of 150 correct"),
				"the display states the correct count — got: " + display);

		File png = new File(props.getPngFile());
		assertTrue(png.isFile() && png.length() > 0,
				"the decision boundary PNG must be written — " + props.getPngFile());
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
