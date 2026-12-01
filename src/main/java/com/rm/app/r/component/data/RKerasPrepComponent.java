package com.rm.app.r.component.data;

import java.util.ArrayList;
import java.util.List;

import com.rm.app.AppPaths;
import com.rm.app.RMAppContext;
import com.rm.app.exception.RMException;
import com.rm.app.log.RMLogger;
import com.rm.app.r.RMEngine;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;

/**
 * Reads a CSV without a header row with explicit column names, and
 * label-encodes its factor column.
 *
 * <p>The generic import cell always reads a header row, so a file that carries
 * none needs its column names supplied with the read — that keeps the dataset
 * bytes untouched.
 */
public class RKerasPrepComponent implements RDataComponent {

	public static final String TYPE_DATA_MODEL_KERASPREP = "dataModel.kerasprep";

	public static final String ATTR_KP_LOCATION = "ATTR_KP_LOCATION";
	public static final String ATTR_KP_DATA_NAME = "ATTR_KP_DATA_NAME";
	public static final String ATTR_KP_COL_NAMES = "ATTR_KP_COL_NAMES";
	public static final String ATTR_KP_ENCODE = "ATTR_KP_ENCODE";
	public static final String ATTR_KP_SEPARATION = "ATTR_KP_SEPARATION";

	/** Marks the payload line inside the console echo. */
	private static final String MARKER = "RMLSKPREP|";

	private String key;

	private String location;

	private String dataName;

	private String colNames;

	private String encode;

	private String separation;

	public RKerasPrepComponent(String key, String location, String dataName,
			String colNames, String encode, String separation) {
		this.key = key;
		this.location = location;
		this.dataName = dataName;
		this.colNames = colNames;
		this.encode = encode;
		this.separation = separation;
	}

	public String getKey() {
		return key;
	}

	public boolean validation() throws Exception {
		if (location == null || "".equals(location = location.trim())) {
			throw new RMException(key
					+ ":  Please input the Data File in Keras Preparation!");
		}
		if (dataName == null || "".equals(dataName = dataName.trim())) {
			dataName = "keras_data";
		}
		if (colNames == null || "".equals(colNames = colNames.trim())) {
			throw new RMException(key
					+ ":  Please input the Column Names in Keras Preparation!");
		}
		if (separation == null || "".equals(separation = separation.trim())) {
			separation = ",";
		}
		if (encode != null) {
			encode = encode.trim();
		}
		return true;
	}

	public String getDataParaName() {
		return dataName;
	}

	public String getRCommand(RFlowProperties properties) {
		StringBuilder c = new StringBuilder();
		String path = AppPaths.resolve(RMAppContext.applicationPath, location);
		if (path != null) {
			// Windows paths must be normalized for R: a backslash is an escape
			// character inside an R string
			path = path.replace('\\', '/');
		}
		c.append(dataName).append(" <- read.csv('").append(path)
				.append("', header = FALSE, col.names = c(")
				.append(nameList(colNames)).append("), sep = '")
				.append(separation).append("', stringsAsFactors = FALSE)\n");
		if (encode != null && !"".equals(encode)) {
			c.append(dataName).append("$").append(encode)
					.append(" <- as.integer(factor(").append(dataName).append("$")
					.append(encode).append("))\n");
		}
		c.append("cat(paste0('").append(MARKER).append("', nrow(").append(dataName)
				.append("), '|', ncol(").append(dataName).append(")))\n");
		return c.toString();
	}

	/** The comma-separated column names as an R character vector. */
	private static String nameList(String names) {
		String[] parts = names.split(",");
		StringBuilder list = new StringBuilder();
		for (int i = 0; i < parts.length; i++) {
			String n = parts[i].trim();
			if ("".equals(n)) {
				continue;
			}
			if (list.length() > 0) {
				list.append(", ");
			}
			list.append("'").append(n).append("'");
		}
		return list.toString();
	}

	public long holdedMS() {
		return 1500L;
	}

	/**
	 * The shared numeric-variable reader treats the echo containing the frame
	 * name as a failure, and this component's command names the frame — so the
	 * numeric column names are read with a dedicated call after the
	 * preparation has run.
	 */
	public List<String> getAllNumericVariables() {
		List<String> list = new ArrayList<String>();
		RMEngine.executeAndWaitReturn(getRCommand(null), 300, false);
		String info = RMEngine.executeAndWaitReturn(
				"paste(names(" + dataName + ")[sapply(" + dataName
						+ ", is.numeric)], collapse=',')",
				200, false);
		if (info == null) {
			return list;
		}
		int line = info.lastIndexOf("[1]");
		if (line < 0) {
			return list;
		}
		String names = info.substring(line + 3).replace('"', ' ').trim();
		for (String n : names.split(",")) {
			if (!n.trim().isEmpty()) {
				list.add(n.trim());
			}
		}
		return list;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String str = sb == null ? "" : sb.toString();
		int marker = str.lastIndexOf(MARKER);
		if (marker < 0) {
			RMLogger.warn("keras preparation: no payload (" + key + ")");
			return RComponent.SUCEESS;
		}
		String payload = str.substring(marker + MARKER.length());
		int newline = payload.indexOf('\n');
		if (newline >= 0) {
			payload = payload.substring(0, newline);
		}
		String[] parts = payload.trim().split("\\|");
		if (parts.length >= 2) {
			RMLogger.info("prepared " + parts[0].trim() + " rows and "
					+ parts[1].trim() + " columns");
		}
		return RComponent.SUCEESS;
	}

	public boolean equals(RDataComponent com) {
		return com instanceof RKerasPrepComponent && key.equals(com.getKey());
	}
}
