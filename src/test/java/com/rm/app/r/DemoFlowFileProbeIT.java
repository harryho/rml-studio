package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
 * The committed demo flow file, opened through the product loader and run:
 * the file itself must validate, run and explain its outcome.
 *
 * <p>The probe row beside it builds the same chain in memory; this row proves
 * the saved file — the one the studio ships and the demo catalogue names —
 * carries the same behaviour.
 */
class DemoFlowFileProbeIT {

	private static final String FLOW = "demo/flows/nnet-iris.rmls";

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for DemoFlowFileProbeIT");
		assertNotNull(RMEngine.MAINRCONSOLE, "console for DemoFlowFileProbeIT");
		RMAppContext.set(RMAppConst.RM_GRAPH, new RMGraph(new RMModel()));
		RMAppContext.set(RMAppConst.RM_GRAPH_CELL_VIEW_FACTORY,
				new RMCellViewFactory());
		RMAppContext.getGraph().getGraphLayoutCache()
				.setFactory(new RMCellViewFactory());
		TextWindow.info.clear();
	}

	@Test
	@DisplayName("P-DEMOFILE — the shipped demo file runs and explains its outcome")
	void shippedDemoFileRunsAndExplains() throws Exception {
		boolean opened = RMXMLLoader.loadXML(FLOW);
		assertTrue(opened, "the product loader must open " + FLOW);

		assertTrue(RMFlowValidator.isValidResearchFlow(RMAppContext.getGraph()),
				"the shipped demo flow must validate — validator said: "
						+ com.rm.app.validate.RMFlowValidationMessage.getErrorMessage());

		List flows = buildRunnableFlows();
		assertEquals(1, flows.size(), "the demo flow is one research flow");
		RFlow flow = (RFlow) flows.get(0);
		RFlowProperties props = flow.getProperties();
		List items = itemsOf(flow);
		assertEquals(7, items.size(),
				"the shipped demo flow carries seven items (import, split, nn, predict, accuracy, confusion, explanation)");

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

		assertTrue(!TextWindow.info.isEmpty(),
				"the shipped demo flow must fill the display window");
		String display = TextWindow.info.get(TextWindow.info.size() - 1);
		assertTrue(display.contains("nn_model"), "the display names the model");
		assertTrue(display.contains("44 of 45 correct"),
				"the display states the correct count — got: " + display);
		System.out.println("P-DEMOFILE display:\n" + display);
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
