package com.rm.app.r.component.data;

import com.rm.app.exception.RMException;
import com.rm.app.log.RMLogger;
import com.rm.app.r.RMEngine;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * The scaled 70/30 split for the keras flows: emits the training and test
 * feature matrices (the test scaling reuses the training set's centre and
 * scale) plus the binary target vectors. Both R and TensorFlow seeds are
 * pinned here — the TensorFlow seed also pins weight init and batch order
 * in the model component that follows.
 */
public class RKerasSplitComponent implements RDataComponent {

	public static final String TYPE_DATA_MODEL_KERASSPLIT = "dataModel.kerassplit";

	public static final String ATTR_KS_INPUT = "ATTR_KS_INPUT";
	public static final String ATTR_KS_TARGET = "ATTR_KS_TARGET";
	public static final String ATTR_KS_RATIO = "ATTR_KS_RATIO";
	public static final String ATTR_KS_SEED = "ATTR_KS_SEED";
	public static final String ATTR_KS_PYTHON = "ATTR_KS_PYTHON";

	/** Marks the payload line inside the console echo. */
	private static final String MARKER = "RMLSPREP|";

	private String key;

	private String inputData;

	private String target;

	private String ratio;

	private String seed;

	private String python;

	public RKerasSplitComponent(String key, String inputData, String target,
			String ratio, String seed, String python) {
		this.key = key;
		this.inputData = inputData;
		this.target = target;
		this.ratio = ratio;
		this.seed = seed;
		this.python = python;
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
			throw new RMException(key + ":  Please imput the Data Frame in Keras Split!");
		}
		if (target == null || "".equals(target = target.trim())) {
			target = "label";
		}
		if (ratio == null || "".equals(ratio = ratio.trim())) {
			ratio = "0.7";
		}
		if (seed == null || "".equals(seed = seed.trim())) {
			seed = "42";
		}
		if (python == null || "".equals(python = python.trim())) {
			// the accepted backend pairing (environment pins ledger): the TF
			// virtual environment keras3/reticulate must load before
			// library(keras3) runs
			python = "C:/Users/harry/scoop/persist/tfenv/Scripts/python.exe";
		}
		return true;
	}

	public String getDataParaName() {
		return inputData;
	}

	public String getRCommand(RFlowProperties properties) {
		StringBuilder c = new StringBuilder();
		c.append("Sys.setenv(RETICULATE_PYTHON = '").append(python).append("')\n");
		c.append("library(keras3)\n");
		c.append("set.seed(").append(seed).append(")\n");
		c.append("tensorflow::set_random_seed(").append(seed).append(")\n");
		c.append("ks_features <- setdiff(names(").append(inputData)
				.append("), c('").append(target).append("'))\n");
		c.append("ks_idx <- sample(seq_len(nrow(").append(inputData)
				.append(")), size = floor(").append(ratio).append(" * nrow(")
				.append(inputData).append(")))\n");
		c.append("X_train <- scale(").append(inputData).append("[ks_idx, ks_features])\n");
		c.append("X_test <- scale(").append(inputData).append("[-ks_idx, ks_features], center = attr(X_train, 'scaled:center'), scale = attr(X_train, 'scaled:scale'))\n");
		c.append("y_train <- ").append(inputData).append("[ks_idx, '").append(target).append("']\n");
		c.append("y_test <- ").append(inputData).append("[-ks_idx, '").append(target).append("']\n");
		c.append("cat(paste0('").append(MARKER).append("', nrow(X_train), '|', nrow(X_test)))\n");
		return c.toString();
	}

	public long holdedMS() {
		return 1500L;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String str = sb == null ? "" : sb.toString();
		int marker = str.lastIndexOf(MARKER);
		if (marker < 0) {
			RMLogger.warn("keras split: no payload (" + key + ")");
			return RComponent.SUCEESS;
		}
		String payload = str.substring(marker + MARKER.length());
		int newline = payload.indexOf('\n');
		if (newline >= 0) {
			payload = payload.substring(0, newline);
		}
		String[] parts = payload.trim().split("\\|");
		if (parts.length >= 2) {
			RMLogger.info("keras split: " + parts[0].trim() + " training rows, "
					+ parts[1].trim() + " test rows");
		}
		return RComponent.SUCEESS;
	}

	/**
	 * The loader requires at least two numeric variables per data cell; the
	 * build command runs here so the split exists for the flow.
	 */
	public List<String> getAllNumericVariables() {
		RMEngine.executeAndWaitReturn(getRCommand(null), 200, false);
		List<String> columns = new ArrayList<String>();
		columns.add(target);
		columns.add("X_train");
		return columns;
	}

	public boolean equals(RDataComponent com) {
		return com instanceof RKerasSplitComponent && key.equals(com.getKey());
	}
}
