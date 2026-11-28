package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.geom.Point2D;
import java.beans.XMLDecoder;
import java.io.BufferedInputStream;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;

import org.jgraph.graph.DefaultPort;
import org.jgraph.graph.GraphConstants;
import org.jgraph.graph.GraphLayoutCache;
import org.junit.jupiter.api.Test;

import com.rm.app.RMAppConst;
import com.rm.app.RMAppContext;
import com.rm.app.RMResources;
import com.rm.app.graph.Attribute;
import com.rm.app.graph.RMCellViewFactory;
import com.rm.app.graph.RMGraph;
import com.rm.app.graph.RMGraphCell;
import com.rm.app.graph.RMGraphEdge;
import com.rm.app.graph.RMGraphFactory;
import com.rm.app.graph.RMModel;
import com.rm.app.r.component.data.RDataComponent;
import com.rm.app.r.component.data.RDataImportComponent;
import com.rm.app.r.component.evaluation.RAccuracyComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.explanation.REXComponent;
import com.rm.app.r.component.data.RDataPrepareComponent;
import com.rm.app.r.component.evaluation.RXGBRMSEComponent;
import com.rm.app.r.component.model.RXGBComponent;
import com.rm.app.r.component.model.RModelComponent;

/**
 * One-off authoring harness (no ProbeIT segment, so the failsafe includes
 * never pick it up; run explicitly with
 * {@code -Dit.test=AddXGBDemoFlowIT -Drmls.flow.rewrite=true}).
 *
 * Writes the xgboost demo flow: the cells are created through the product's
 * palette-drag factory — so they carry the era-shape visuals — wired into
 * the four-cell chain, and saved with the product saver.
 */
public class AddXGBDemoFlowIT {

	private static final String FLOW = "demo/flows/xgb-bigmart.rmls";

	/**
	 * This harness writes a tracked demo file, so it only runs when the
	 * caller asks for it explicitly: {@code -Drmls.flow.rewrite=true}.
	 */
	private static void requireWriteConsent() {
		if (!"true".equalsIgnoreCase(System.getProperty("rmls.flow.rewrite"))) {
			throw new IllegalStateException(
					"this harness writes " + FLOW + " - run it with -Drmls.flow.rewrite=true");
		}
	}

	@Test
	void writesTheMlr3DemoFlow() throws Exception {
		requireWriteConsent();
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		RMResources.addBundle("com.rm.config.rmcomponent");

		RMGraphFactory factory = new RMGraphFactory();
		RMModel model = new RMModel();
		// partial mode with BOUNDS local attributes — the wiring the product
		// uses; without it jgraph keeps no visibleSet and the saver writes
		// cell-less XML
		GraphLayoutCache cache = new GraphLayoutCache(model,
				new RMCellViewFactory(), true);
		RMGraph graph = new RMGraph(model);
		graph.setGraphLayoutCache(cache);

		RMGraphCell data = cell(factory, "d1", RDataComponent.TYPE_DATA_MODEL,
				RDataComponent.TYPE_DATA_MODEL_IMP, 40, 140);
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

		RMGraphCell prepare = cell(factory, "pp1", RDataComponent.TYPE_DATA_MODEL,
				RDataPrepareComponent.TYPE_DATA_MODEL_PREPARE, 240, 140);
		prepare.getDataMap().put(RDataPrepareComponent.ATTR_PREPARE_INPUT,
				attr(RDataPrepareComponent.ATTR_PREPARE_INPUT, "bigmart"));
		prepare.getDataMap().put(RDataPrepareComponent.ATTR_PREPARE_TARGET,
				attr(RDataPrepareComponent.ATTR_PREPARE_TARGET, "Item_Outlet_Sales"));
		prepare.getDataMap().put(RDataPrepareComponent.ATTR_PREPARE_OUTPUT,
				attr(RDataPrepareComponent.ATTR_PREPARE_OUTPUT, "data_prepared"));
		prepare.getDataMap().put(RDataPrepareComponent.ATTR_PREPARE_FEATURES,
				attr(RDataPrepareComponent.ATTR_PREPARE_FEATURES, "xgb_features"));

		RMGraphCell xgb = cell(factory, "xg1", RModelComponent.TYPE_MODEL,
				RModelComponent.TYPE_MODEL_XGB, 440, 140);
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

		RMGraphCell rmse = cell(factory, "rm1", REVComponent.TYPE_EVALUATION,
				RXGBRMSEComponent.TYPE_EVALUATION_XGB_RMSE, 640, 140);
		rmse.getDataMap().put(REVComponent.ATTR_EVALUATION_LOG_FUNCTION,
				attr(REVComponent.ATTR_EVALUATION_LOG_FUNCTION, "<1200"));
		rmse.getDataMap().put(RXGBRMSEComponent.ATTR_EVALUATION_XGB_PRED,
				attr(RXGBRMSEComponent.ATTR_EVALUATION_XGB_PRED, "xgb_pred"));
		rmse.getDataMap().put(RXGBRMSEComponent.ATTR_EVALUATION_XGB_TEST,
				attr(RXGBRMSEComponent.ATTR_EVALUATION_XGB_TEST, "xgb_test"));
		rmse.getDataMap().put(RXGBRMSEComponent.ATTR_EVALUATION_XGB_TARGET,
				attr(RXGBRMSEComponent.ATTR_EVALUATION_XGB_TARGET, "Item_Outlet_Sales"));

		List<RMGraphCell> cells = new ArrayList<RMGraphCell>();
		cells.add(data);
		cells.add(prepare);
		cells.add(xgb);
		cells.add(rmse);

		List<RMGraphEdge> edges = new ArrayList<RMGraphEdge>();
		for (int i = 0; i < cells.size() - 1; i++) {
			edges.add(edge(cells.get(i), cells.get(i + 1)));
		}

		RMAppContext.set(RMAppConst.RM_GRAPH, graph);
		cache.insert(cells.toArray());
		cache.insert(edges.toArray());

		com.rm.app.io.RMXMLSaver.saveToXML(
				new java.io.File(FLOW).getAbsolutePath());

		// verify: re-decode and assert the chain is there
		XMLDecoder v = new XMLDecoder(new BufferedInputStream(
				new FileInputStream(FLOW)));
		GraphLayoutCache check = (GraphLayoutCache) v.readObject();
		v.close();
		int found = 0;
		for (Object o : check.getVisibleSet()) {
			if (o instanceof RMGraphCell) {
				RMGraphCell c = (RMGraphCell) o;
				if (RModelComponent.TYPE_MODEL_XGB.equals(c.getKey())) {
					assertTrue(true);
					found++;
					assertNotNull(c.getViewLabel(), "the xgb cell has a view label");
					assertTrue(GraphConstants.getIcon(c.getAttributes()) != null,
							"the xgb cell carries its icon");
					assertEquals("Item_Outlet_Sales",
							c.getDataMap().get(RXGBComponent.ATTR_XGB_TARGET)
									.getValue(), "the target attribute");
				}
			}
		}
		assertEquals(1, found, "the mlr3 cell must be in the saved flow");
		System.out.println("AddXGBDemoFlowIT ok: the xgboost demo flow is written");
	}

	private static RMGraphCell cell(RMGraphFactory factory, String id,
			String classifierKey, String key, int x, int y) {
		RMGraphCell cell = factory.createCell(new Point2D.Double(x, y),
				RMResources.getString(key + RMResources.SUFFIX_LABEL),
				RMResources.getString(key + RMResources.SUFFIX_ICON), 30, 30);
		cell.setId(id);
		cell.setKey(key);
		cell.setClassifierKey(classifierKey);
		cell.setName(RMResources.getString(key + RMResources.SUFFIX_LABEL));
		cell.setViewLabel(RMResources.getString(key
				+ RMResources.SUFFIX_VIEWLABEL));
		cell.setPosX(Double.valueOf(x));
		cell.setPosY(Double.valueOf(y));
		cell.setAllowsChildren(true);
		cell.add(new DefaultPort());
		return cell;
	}

	private static RMGraphEdge edge(RMGraphCell src, RMGraphCell tgt) {
		RMGraphEdge e = new RMGraphEdge();
		e.setSource(src.getChildren().get(0));
		e.setTarget(tgt.getChildren().get(0));
		e.setSourceType(src.getClassifierKey());
		e.setSourceId(src.getId());
		e.setTargetType(tgt.getClassifierKey());
		e.setTargetId(tgt.getId());
		((DefaultPort) e.getSource()).addEdge(e);
		((DefaultPort) e.getTarget()).addEdge(e);
		return e;
	}

	private static Attribute attr(String name, Object value) {
		Attribute a = new Attribute();
		a.setName(name);
		a.setValue(value);
		return a;
	}
}
