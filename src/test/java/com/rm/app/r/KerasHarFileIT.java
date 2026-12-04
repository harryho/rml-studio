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
import com.rm.app.r.component.data.RSeqReshapeComponent;
import com.rm.app.r.component.evaluation.RKerasConfusionComponent;
import com.rm.app.r.component.model.RKerasLSTMComponent;
import com.rm.app.r.flow.RFlow;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;
import com.rm.app.validate.RMFlowValidator;

/**
 * The shipped HAR demo flow file, opened through the product loader and run:
 * the file the demo catalogue names must reshape the windows, train the LSTM,
 * score it and explain the outcome.
 *
 * <p>Every attribute must be in the file under its own id — the defect class
 * that once shipped a row whose logic function the studio could not read.
 *
 * <p>SLOW SUITE: the row reads the pinned window files and trains a real
 * network, so it is excluded from the primary gate by its name; run it
 * explicitly with {@code -Dit.test=KerasHarFileIT}.
 */
class KerasHarFileIT {

	private static final String FLOW = "demo/flows/keras-har.rmls";

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for KerasHarFileIT");
		assertNotNull(RMEngine.MAINRCONSOLE, "console for KerasHarFileIT");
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
	@DisplayName("P-KERAS-HAR-FILE — the shipped HAR demo file runs and explains itself")
	void shippedHarFileRunsAndExplains() throws Exception {
		assertTrue(RMXMLLoader.loadXML(FLOW), "the product loader must open " + FLOW);
		assertTrue(RMFlowValidator.isValidResearchFlow(RMAppContext.getGraph()),
				"the shipped HAR flow must validate — validator said: "
						+ com.rm.app.validate.RMFlowValidationMessage.getErrorMessage());

		assertCellAttributes();

		RFlow flow = (RFlow) buildRunnableFlows().get(0);
		RFlowProperties props = flow.getProperties();
		props.setPngFile(RMAppContext.cachePath + "keras-har-file-probe.png");
		List items = itemsOf(flow);
		assertEquals(3, items.size(),
				"the shipped HAR flow carries three items (reshaping, lstm, confusion)");

		for (int i = 0; i < items.size(); i++) {
			RComponent item = (RComponent) items.get(i);
			String cmd = item.getRCommand(props);
			String echo = "";
			if (cmd != null && cmd.trim().length() > 0) {
				echo = RMEngine.executeAndWaitReturn(cmd, 900_000L, false);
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
				"the shipped HAR flow must fill the display window");
		String display = TextWindow.info.get(TextWindow.info.size() - 1);
		assertTrue(display.contains("Accuracy:"), "the display states the accuracy");
		assertTrue(display.contains("Confusion matrix"),
				"the display states the confusion table");
		System.out.println("P-KERAS-HAR-FILE display:\n" + display);

		File png = new File(props.getPngFile());
		assertTrue(png.isFile() && png.length() > 0,
				"the confusion heatmap PNG must be written — " + props.getPngFile());
	}

	/** Every attribute the components read must be in the file, under its own id. */
	private static void assertCellAttributes() {
		boolean reshape = false;
		boolean model = false;
		boolean evaluation = false;
		for (Object o : RMAppContext.getGraph().getGraphLayoutCache().getVisibleSet()) {
			if (!(o instanceof RMGraphCell)) {
				continue;
			}
			RMGraphCell cell = (RMGraphCell) o;
			if (RSeqReshapeComponent.TYPE_DATA_MODEL_SEQRESHAPE.equals(cell.getKey())) {
				reshape = true;
				assertEquals("demo/data/UCI HAR Dataset",
						value(cell, RSeqReshapeComponent.ATTR_SR_ROOT),
						"the reshaping cell's dataset folder");
				assertEquals("128", value(cell, RSeqReshapeComponent.ATTR_SR_WINDOW),
						"the reshaping cell's window length");
			} else if (RKerasLSTMComponent.TYPE_MODEL_KERASLSTM.equals(cell.getKey())) {
				model = true;
				assertEquals("50", value(cell, RKerasLSTMComponent.ATTR_KL_EPOCHS),
						"the model's epochs");
				assertEquals("1024",
						value(cell, RKerasLSTMComponent.ATTR_KL_BATCH_SIZE),
						"the model's batch size");
			} else if (RKerasConfusionComponent.TYPE_EVALUATION_KERAS_CONFUSION.equals(cell.getKey())) {
				evaluation = true;
				assertEquals(">0.85",
						value(cell, RKerasConfusionComponent.ATTR_EVALUATION_KERAS_CONF_EXPRESS),
						"the evaluation row's logic function");
			}
		}
		assertTrue(reshape, "the shipped flow must carry the reshaping cell");
		assertTrue(model, "the shipped flow must carry the model cell");
		assertTrue(evaluation, "the shipped flow must carry the evaluation cell");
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
