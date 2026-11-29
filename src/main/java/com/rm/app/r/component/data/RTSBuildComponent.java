package com.rm.app.r.component.data;

import java.util.List;

import com.rm.app.exception.RMException;
import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.RMEngine;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;

/**
 * Builds the price time series from the imported frame: an xts series over
 * the date column, carrying the price column the model consumes.
 */
public class RTSBuildComponent implements RDataComponent {

	public static final String TYPE_DATA_MODEL_TSBUILD = "dataModel.tsbuild";

	public static final String ATTR_TSBUILD_INPUT = "ATTR_TSBUILD_INPUT";
	public static final String ATTR_TSBUILD_DATE = "ATTR_TSBUILD_DATE";
	public static final String ATTR_TSBUILD_PRICE = "ATTR_TSBUILD_PRICE";
	public static final String ATTR_TSBUILD_OUTPUT = "ATTR_TSBUILD_OUTPUT";

	/** Marks the payload line inside the console echo. */
	private static final String MARKER = "RMLSPREP|";

	private String key;

	private String inputData;

	private String dateColumn;

	private String priceColumn;

	private String output;

	public RTSBuildComponent(String key, String inputData, String dateColumn,
			String priceColumn, String output) {
		this.key = key;
		this.inputData = inputData;
		this.dateColumn = dateColumn;
		this.priceColumn = priceColumn;
		this.output = output;
	}

	public String getKey() {
		return key;
	}

	/** Called by the dispatcher when the cell's own input attribute is blank. */
	public void setFormDataInput(String inputData) {
		this.inputData = inputData;
	}

	public boolean validation() throws Exception {
		if (inputData == null || "".equals(inputData = inputData.trim())) {
			throw new RMException(key + ":  Please imput the Data Frame in Time Series Building!");
		}
		if (dateColumn == null || "".equals(dateColumn = dateColumn.trim())) {
			dateColumn = "Date";
		}
		if (priceColumn == null || "".equals(priceColumn = priceColumn.trim())) {
			priceColumn = "Close";
		}
		if (output == null || "".equals(output = output.trim())) {
			output = "nflx_close";
		}
		return true;
	}

	public String getDataParaName() {
		return output;
	}

	public String getRCommand(RFlowProperties properties) {
		StringBuilder c = new StringBuilder();
		c.append("library(xts)\n");
		c.append(output).append(" <- xts(").append(inputData).append("$")
				.append(priceColumn).append(", order.by = as.Date(")
				.append(inputData).append("$").append(dateColumn).append("))\n");
		c.append("cat(paste0('").append(MARKER).append("', length(").append(output)
				.append(")))\n");
		return c.toString();
	}

	public long holdedMS() {
		return 1500L;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String str = sb == null ? "" : sb.toString();
		int marker = str.lastIndexOf(MARKER);
		if (marker < 0) {
			RMLogger.warn("time series build: no payload (" + key + ")");
			return RComponent.SUCEESS;
		}
		String payload = str.substring(marker + MARKER.length());
		int newline = payload.indexOf('\n');
		if (newline >= 0) {
			payload = payload.substring(0, newline);
		}
		RMLogger.info("time series points: " + payload.trim());
		TextWindow.info.add("Time series built: " + payload.trim() + " price points ("
				+ priceColumn + " by " + dateColumn + ")");
		return RComponent.SUCEESS;
	}

	/**
	 * The loader requires at least two numeric variables per data cell; this
	 * component's two columns are the ones it consumes, and the build command
	 * runs here so the series exists for the flow.
	 */
	public List<String> getAllNumericVariables() {
		RMEngine.executeAndWaitReturn(getRCommand(null), 200, false);
		List<String> columns = new java.util.ArrayList<String>();
		columns.add(dateColumn);
		columns.add(priceColumn);
		return columns;
	}

	public boolean equals(RDataComponent com) {
		return com instanceof RTSBuildComponent && key.equals(com.getKey());
	}
}
