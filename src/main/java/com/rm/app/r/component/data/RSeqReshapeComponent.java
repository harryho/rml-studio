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
 * Reads the time-series window files and reshapes them for a recurrent
 * network: each window becomes a [steps, axes] plane, and the activity labels
 * become one-hot rows.
 *
 * <p>The window files hold the flattened window — the time steps of the nine
 * channels, one window per row — so the plane is built by filling the array in
 * that order.
 */
public class RSeqReshapeComponent implements RDataComponent {

	public static final String TYPE_DATA_MODEL_SEQRESHAPE = "dataModel.seqreshape";

	public static final String ATTR_SR_ROOT = "ATTR_SR_ROOT";
	public static final String ATTR_SR_WINDOW = "ATTR_SR_WINDOW";
	public static final String ATTR_SR_AXES = "ATTR_SR_AXES";
	public static final String ATTR_SR_CLASSES = "ATTR_SR_CLASSES";
	public static final String ATTR_SR_PYTHON = "ATTR_SR_PYTHON";

	/** Marks the payload line inside the console echo. */
	private static final String MARKER = "RMLSSQ|";

	private String key;

	private String root;

	private String window;

	private String axes;

	private String classes;

	private String python;

	public RSeqReshapeComponent(String key, String root, String window,
			String axes, String classes, String python) {
		this.key = key;
		this.root = root;
		this.window = window;
		this.axes = axes;
		this.classes = classes;
		this.python = python;
	}

	public String getKey() {
		return key;
	}

	public boolean validation() throws Exception {
		if (root == null || "".equals(root = root.trim())) {
			throw new RMException(key
					+ ":  Please input the Dataset Folder in Sequence Reshaping!");
		}
		if (window == null || "".equals(window = window.trim())) {
			window = "128";
		}
		if (axes == null || "".equals(axes = axes.trim())) {
			axes = "9";
		}
		if (classes == null || "".equals(classes = classes.trim())) {
			classes = "6";
		}
		if (python == null || "".equals(python = python.trim())) {
			// the accepted backend pairing (environment pins ledger): the TF
			// virtual environment must load before keras3 does
			python = "C:/Users/harry/scoop/persist/tfenv/Scripts/python.exe";
		}
		return true;
	}

	/** The names the flow's downstream cells consume. */
	public String getDataParaName() {
		return "X_train";
	}

	public String getRCommand(RFlowProperties properties) {
		StringBuilder c = new StringBuilder();
		c.append("Sys.setenv(RETICULATE_PYTHON = '").append(python).append("')\n");
		c.append("library(keras3)\n");
		c.append("har_window <- ").append(window).append("\n");
		c.append("har_axes <- ").append(axes).append("\n");
		c.append("har_classes <- ").append(classes).append("\n");
		c.append("read.window <- function(p, w, a) { m <- as.matrix(read.table(p)); array(m, dim = c(dim(m)[1], w, a)) }\n");
		c.append("X_train <- read.window('").append(path("train/X_train.txt"))
				.append("', har_window, har_axes)\n");
		c.append("X_test <- read.window('").append(path("test/X_test.txt"))
				.append("', har_window, har_axes)\n");
		c.append("y_train <- read.table('").append(path("train/y_train.txt"))
				.append("')[[1]]\n");
		c.append("y_test <- read.table('").append(path("test/y_test.txt"))
				.append("')[[1]]\n");
		c.append("y_train_oh <- to_categorical(y_train - 1, har_classes)\n");
		c.append("y_test_oh <- to_categorical(y_test - 1, har_classes)\n");
		c.append("cat(paste0('").append(MARKER).append("', length(y_train), '|', ")
				.append("length(y_test), '|', har_window, '|', har_axes, '|', ")
				.append("har_classes))\n");
		return c.toString();
	}

	/** The dataset root, resolved against the application root. */
	private String path(String relative) {
		String base = AppPaths.resolve(RMAppContext.applicationPath, root);
		if (base == null) {
			return relative;
		}
		// Windows paths must be normalized for R: a backslash is an escape
		// character inside an R string
		return base.replace('\\', '/') + "/" + relative;
	}

	public long holdedMS() {
		return 30000L;
	}

	/**
	 * The window arrays carry no column names, so the names the downstream
	 * cells consume are the ones this component produced. The preparation
	 * itself runs here, so the arrays exist before the model cell needs them.
	 */
	public List<String> getAllNumericVariables() {
		List<String> list = new ArrayList<String>();
		RMEngine.executeAndWaitReturn(getRCommand(null), 300_000L, false);
		list.add("y_train");
		list.add("X_train");
		return list;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String str = sb == null ? "" : sb.toString();
		int marker = str.lastIndexOf(MARKER);
		if (marker < 0) {
			RMLogger.warn("sequence reshaping: no payload (" + key + ")");
			return RComponent.SUCEESS;
		}
		String payload = str.substring(marker + MARKER.length());
		int newline = payload.indexOf('\n');
		if (newline >= 0) {
			payload = payload.substring(0, newline);
		}
		String[] parts = payload.trim().split("\\|");
		if (parts.length >= 5) {
			RMLogger.info("reshaped " + parts[0].trim() + " training and "
					+ parts[1].trim() + " test windows of " + parts[2].trim()
					+ " steps x " + parts[3].trim() + " axes");
		}
		return RComponent.SUCEESS;
	}

	public boolean equals(RDataComponent com) {
		return com instanceof RSeqReshapeComponent && key.equals(com.getKey());
	}
}
