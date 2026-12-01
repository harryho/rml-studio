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
import com.rm.app.graph.RMGraphCell;
import com.rm.app.graph.RMModel;
import com.rm.app.io.RMXMLLoader;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.component.data.RKerasPrepComponent;
import com.rm.app.r.component.evaluation.RKerasEvaluateComponent;
import com.rm.app.r.component.model.RKerasModelComponent;
import com.rm.app.r.flow.RFlow;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;
import com.rm.app.validate.RMFlowValidator;

/**
 * The shipped abalone demo flow file, opened through the product loader and
 * run: the file the demo catalogue names must train, evaluate and explain.
 *
 * <p>The probe row beside it builds the same chain in memory; this row proves
 * the saved file carries the same behaviour — the attribute ids included, the
 * defect class that once shipped a row whose logic function the studio could
 * not read.
 *
 * <p>SLOW SUITE: the row trains a real network, so it is excluded from the
 * primary gate by its name; run it explicitly with
 * {@code -Dit.test=KerasAbaloneFileIT}.
 */
class KerasAbaloneFileIT {

	private static final String FLOW = "demo/flows/keras-abalone.rmls";

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for KerasAbaloneFileIT");
		assertNotNull(RMEngine.MAINRCONSOLE, "console for KerasAbaloneFileIT");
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
	@DisplayName("P-KERAS-ABALONE-FILE — the shipped abalone demo file runs and explains itself")
	void shippedAbaloneFileRunsAndExplains() throws Exception {
		assertTrue(RMXMLLoader.loadXML(FLOW), "the product loader must open " + FLOW);
		assertTrue(RMFlowValidator.isValidResearchFlow(RMAppContext.getGraph()),
				"the shipped abalone flow must validate — validator said: "
						+ com.rm.app.validate.RMFlowValidationMessage.getErrorMessage());

		assertCellAttributes();

		RFlow flow = (RFlow) buildRunnableFlows().get(0);
		RFlowProperties props = flow.getProperties();
		props.setPngFile(RMAppContext.cachePath + "keras-abalone-file-probe.png");
		List items = itemsOf(flow);
		assertEquals(4, items.size(),
				"the shipped abalone flow carries four items (preparation, split, model, evaluate)");

		for (int i = 0; i < items.size(); i++) {
			RComponent item = (RComponent) items.get(i);
			String cmd = item.getRCommand(props);
			String echo = "";
			if (cmd != null && cmd.trim().length() > 0) {
				echo = RMEngine.executeAndWaitReturn(cmd, 300_000L, false);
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

		assertTrue(!TextWindow.info.isEmpty(),
				"the shipped abalone flow must fill the display window");
		String display = TextWindow.info.get(TextWindow.info.size() - 1);
		assertTrue(display.contains("MSE:"), "the display states the MSE");
		assertTrue(display.contains("RMSE:"), "the display states the RMSE");
		System.out.println("P-KERAS-ABALONE-FILE display:\n" + display);

		File png = new File(props.getPngFile());
		assertTrue(png.isFile() && png.length() > 0,
				"the training history PNG must be written — " + props.getPngFile());
	}

	/** Every attribute the components read must be in the file, under its own id. */
	private static void assertCellAttributes() {
		boolean prep = false;
		boolean model = false;
		boolean evaluate = false;
		for (Object o : RMAppContext.getGraph().getGraphLayoutCache().getVisibleSet()) {
			if (!(o instanceof RMGraphCell)) {
				continue;
			}
			RMGraphCell cell = (RMGraphCell) o;
			if (RKerasPrepComponent.TYPE_DATA_MODEL_KERASPREP.equals(cell.getKey())) {
				prep = true;
				assertEquals("demo/data/abalone.data",
						value(cell, RKerasPrepComponent.ATTR_KP_LOCATION),
						"the preparation's data file");
				assertEquals("Sex", value(cell, RKerasPrepComponent.ATTR_KP_ENCODE),
						"the preparation's encoded column");
			} else if (RKerasModelComponent.TYPE_MODEL_KERAS.equals(cell.getKey())) {
				model = true;
				assertEquals("regression",
						value(cell, RKerasModelComponent.ATTR_KM_TASK),
						"the model's task");
				assertEquals("256,256",
						value(cell, RKerasModelComponent.ATTR_KM_HIDDEN),
						"the model's hidden units");
			} else if (RKerasEvaluateComponent.TYPE_EVALUATION_KERAS_ACC.equals(cell.getKey())) {
				evaluate = true;
				assertEquals("<2.5",
						value(cell, RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_ACC_EXPRESS),
						"the evaluation row's logic function");
				assertEquals("regression",
						value(cell, RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_TASK),
						"the evaluation row's task");
			}
		}
		assertTrue(prep, "the shipped flow must carry the preparation cell");
		assertTrue(model, "the shipped flow must carry the model cell");
		assertTrue(evaluate, "the shipped flow must carry the evaluation cell");
	}

	private static String value(RMGraphCell cell, String id) {
		com.rm.app.graph.Attribute att = (com.rm.app.graph.Attribute) cell
				.getDataMap().get(id);
		assertNotNull(att, "the cell " + cell.getKey() + " must carry " + id);
		return (String) att.getValue();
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
