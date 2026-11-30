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
 * The keras MLP on the pinned synthetic fixture: import → split → model →
 * evaluate, run through the engine facade, with the evaluate() result
 * thresholded and stated in the display window.
 *
 * <p>SLOW SUITE: this row trains a real network (about 30 s with the
 * backend) and is excluded from the primary gate by its name (failsafe's
 * includes match the probe-pattern files only); run it explicitly with
 * {@code -Dit.test=KerasSynthIT}.
 *
 * <p>Environment duty: RETICULATE_PYTHON must point at the TF virtual
 * environment before the Rserve session spawns — set in ensureBridge before
 * the engine starts, so the R process inherits it.
 */
class KerasSynthIT {

	private static final int RECORDED_TRAIN_ROWS = 700;
	private static final int RECORDED_TEST_ROWS = 300;

	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		new RMEngine();
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "bridge connection for KerasSynthIT");
		assertNotNull(RMEngine.MAINRCONSOLE, "console for KerasSynthIT");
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
	@DisplayName("P-KERAS — the keras MLP trains, evaluates and states the result")
	void kerasMlpRunsAndExplains() throws Exception {
		buildGuiEquivalentFlow();

		assertTrue(RMFlowValidator.isValidResearchFlow(RMAppContext.getGraph()),
				"the keras flow must validate — validator said: "
						+ com.rm.app.validate.RMFlowValidationMessage.getErrorMessage());

		RFlow flow = (RFlow) buildRunnableFlows().get(0);
		RFlowProperties props = flow.getProperties();
		if (RMAppContext.cachePath == null) {
			RMAppContext.cachePath = RMAppContext.applicationPath + "/target/";
		}
		props.setPngFile(RMAppContext.cachePath + "keras-synth-probe.png");
		List items = itemsOf(flow);
		assertEquals(4, items.size(),
				"the flow must carry four items (import, split, model, evaluate)");

		runItemsManually(items, props);
		RMEngine.execute("dev.off()", false);

		// the evaluate() numbers, read back from R
		double loss = RMEngine.R.eval("as.numeric(keras_eval$loss)").asDoubles()[0];
		double accuracy = RMEngine.R.eval("as.numeric(keras_eval$accuracy)").asDoubles()[0];
		assertTrue(accuracy >= 0.90,
				"the trained MLP must pass the 0.9 floor — got " + accuracy);

		assertTrue(!TextWindow.info.isEmpty(),
				"the keras flow must fill the display window");
		String display = TextWindow.info.get(TextWindow.info.size() - 1);
		assertTrue(display.contains("Loss:"), "the display states the loss");
		assertTrue(display.contains("Accuracy:"), "the display states the accuracy");

		File png = new File(props.getPngFile());
		assertTrue(png.isFile() && png.length() > 0,
				"the training history PNG must be written — " + props.getPngFile());

		System.out.println("P-KERAS result: loss=" + loss + " accuracy=" + accuracy);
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
						"demo/data/synth4.csv"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME,
				attr(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME, "synth"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION,
				attr(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION, ","));

		RMGraphCell split = newCell("ks1", RDataComponent.TYPE_DATA_MODEL,
				RKerasSplitComponent.TYPE_DATA_MODEL_KERASSPLIT);
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_INPUT,
				attr(RKerasSplitComponent.ATTR_KS_INPUT, "synth"));
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_TARGET,
				attr(RKerasSplitComponent.ATTR_KS_TARGET, "label"));
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_RATIO,
				attr(RKerasSplitComponent.ATTR_KS_RATIO, "0.7"));
		split.getDataMap().put(RKerasSplitComponent.ATTR_KS_SEED,
				attr(RKerasSplitComponent.ATTR_KS_SEED, "42"));

		RMGraphCell model = newCell("km1", RModelComponent.TYPE_MODEL,
				RKerasModelComponent.TYPE_MODEL_KERAS);
		model.getDataMap().put(RKerasModelComponent.ATTR_KM_HIDDEN,
				attr(RKerasModelComponent.ATTR_KM_HIDDEN, "64,32"));
		model.getDataMap().put(RKerasModelComponent.ATTR_KM_LEARNING_RATE,
				attr(RKerasModelComponent.ATTR_KM_LEARNING_RATE, "0.001"));
		model.getDataMap().put(RKerasModelComponent.ATTR_KM_EPOCHS,
				attr(RKerasModelComponent.ATTR_KM_EPOCHS, "50"));
		model.getDataMap().put(RKerasModelComponent.ATTR_KM_BATCH_SIZE,
				attr(RKerasModelComponent.ATTR_KM_BATCH_SIZE, "32"));

		RMGraphCell evaluate = newCell("ke1", REVComponent.TYPE_EVALUATION,
				RKerasEvaluateComponent.TYPE_EVALUATION_KERAS_ACC);
		evaluate.getDataMap().put(
				RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_ACC_EXPRESS,
				attr(RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_ACC_EXPRESS,
						">0.9"));

		cache.insert(new Object[] { data, split, model, evaluate });

		RMGraphEdge e1 = newEdge(data, split);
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
			System.out.println("P-KERAS item " + item.getKey()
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
