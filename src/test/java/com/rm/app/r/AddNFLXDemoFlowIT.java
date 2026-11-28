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
import com.rm.app.r.component.data.RTSBuildComponent;
import com.rm.app.r.component.evaluation.RForecastAccuracyComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.model.RARIMAComponent;
import com.rm.app.r.component.model.RModelComponent;

/**
 * One-off authoring harness (no ProbeIT segment, so the failsafe includes
 * never pick it up; run explicitly with
 * {@code -Dit.test=AddNFLXDemoFlowIT -Drmls.flow.rewrite=true}).
 *
 * Writes the ARIMA forecast demo flow through the product's save path.
 */
public class AddNFLXDemoFlowIT {

	private static final String FLOW = "demo/flows/nflx-forecast.rmls";

	private static void requireWriteConsent() {
		if (!"true".equalsIgnoreCase(System.getProperty("rmls.flow.rewrite"))) {
			throw new IllegalStateException(
					"this harness writes " + FLOW + " - run it with -Drmls.flow.rewrite=true");
		}
	}

	@Test
	void writesTheArimaDemoFlow() throws Exception {
		requireWriteConsent();
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = System.getProperty("user.dir");
		}
		RMResources.addBundle("com.rm.config.rmcomponent");

		RMGraphFactory factory = new RMGraphFactory();
		RMModel model = new RMModel();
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
						"demo/data/NFLX.csv"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME,
				attr(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME, "nflx"));
		data.getDataMap().put(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION,
				attr(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION, ","));

		RMGraphCell tsbuild = cell(factory, "tb1", RDataComponent.TYPE_DATA_MODEL,
				RTSBuildComponent.TYPE_DATA_MODEL_TSBUILD, 240, 140);
		tsbuild.getDataMap().put(RTSBuildComponent.ATTR_TSBUILD_INPUT,
				attr(RTSBuildComponent.ATTR_TSBUILD_INPUT, "nflx"));
		tsbuild.getDataMap().put(RTSBuildComponent.ATTR_TSBUILD_DATE,
				attr(RTSBuildComponent.ATTR_TSBUILD_DATE, "Date"));
		tsbuild.getDataMap().put(RTSBuildComponent.ATTR_TSBUILD_PRICE,
				attr(RTSBuildComponent.ATTR_TSBUILD_PRICE, "Close"));
		tsbuild.getDataMap().put(RTSBuildComponent.ATTR_TSBUILD_OUTPUT,
				attr(RTSBuildComponent.ATTR_TSBUILD_OUTPUT, "nflx_close"));

		RMGraphCell arima = cell(factory, "ar1", RModelComponent.TYPE_MODEL,
				RARIMAComponent.TYPE_MODEL_ARIMA, 440, 140);
		arima.getDataMap().put(RARIMAComponent.ATTR_ARIMA_SERIES,
				attr(RARIMAComponent.ATTR_ARIMA_SERIES, "nflx_close"));
		arima.getDataMap().put(RARIMAComponent.ATTR_ARIMA_RATIO,
				attr(RARIMAComponent.ATTR_ARIMA_RATIO, "0.8"));
		arima.getDataMap().put(RARIMAComponent.ATTR_ARIMA_HORIZON,
				attr(RARIMAComponent.ATTR_ARIMA_HORIZON, "7"));

		RMGraphCell facc = cell(factory, "fa1", REVComponent.TYPE_EVALUATION,
				RForecastAccuracyComponent.TYPE_EVALUATION_FCAST_ACC, 640, 140);
		facc.getDataMap().put(REVComponent.ATTR_EVALUATION_LOG_FUNCTION,
				attr(REVComponent.ATTR_EVALUATION_LOG_FUNCTION, "<1"));
		facc.getDataMap().put(RForecastAccuracyComponent.ATTR_FCAST_SERIES,
				attr(RForecastAccuracyComponent.ATTR_FCAST_SERIES, "nflx_close"));
		facc.getDataMap().put(RForecastAccuracyComponent.ATTR_FCAST_RATIO,
				attr(RForecastAccuracyComponent.ATTR_FCAST_RATIO, "0.8"));
		facc.getDataMap().put(RForecastAccuracyComponent.ATTR_FCAST_HORIZON,
				attr(RForecastAccuracyComponent.ATTR_FCAST_HORIZON, "7"));

		List<RMGraphCell> cells = new ArrayList<RMGraphCell>();
		cells.add(data);
		cells.add(tsbuild);
		cells.add(arima);
		cells.add(facc);

		List<RMGraphEdge> edges = new ArrayList<RMGraphEdge>();
		for (int i = 0; i < cells.size() - 1; i++) {
			edges.add(edge(cells.get(i), cells.get(i + 1)));
		}

		RMAppContext.set(RMAppConst.RM_GRAPH, graph);
		cache.insert(cells.toArray());
		cache.insert(edges.toArray());

		com.rm.app.io.RMXMLSaver.saveToXML(
				new java.io.File(FLOW).getAbsolutePath());

		XMLDecoder v = new XMLDecoder(new BufferedInputStream(
				new FileInputStream(FLOW)));
		GraphLayoutCache check = (GraphLayoutCache) v.readObject();
		v.close();
		int found = 0;
		for (Object o : check.getVisibleSet()) {
			if (o instanceof RMGraphCell) {
				RMGraphCell c = (RMGraphCell) o;
				if (RARIMAComponent.TYPE_MODEL_ARIMA.equals(c.getKey())) {
					found++;
					assertNotNull(c.getViewLabel(), "the arima cell has a view label");
					assertTrue(GraphConstants.getIcon(c.getAttributes()) != null,
							"the arima cell carries its icon");
					assertEquals("0.8",
							c.getDataMap().get(RARIMAComponent.ATTR_ARIMA_RATIO)
									.getValue(), "the ratio attribute");
				}
			}
		}
		assertEquals(1, found, "the arima cell must be in the saved flow");
		System.out.println("AddNFLXDemoFlowIT ok: the arima forecast demo flow is written");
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
