package com.rm.app.r.component.model;

import com.rm.app.exception.RMException;
import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;

public class RNNComponent implements RModelComponent {

	public static final String ATTR_MODEL_FORMULA = "ATTR_MODEL_FORMULA";
	public static final String ATTR_MODEL_DATA = "ATTR_MODEL_DATA";
	public static final String ATTR_MODEL_SIZE = "ATTR_MODEL_SIZE";
	public static final String ATTR_MODEL_MAXIT = "ATTR_MODEL_MAXIT";
	public static final String ATTR_MODEL_SEED = "ATTR_MODEL_SEED";
	public static final String ATTR_MODEL_VAR = RModelComponent.ATTR_MODEL_VAR;

	private String key;

	private String formula;

	private String data;

	private String size;

	private String maxit;

	private String seed;

	private String modelVar;

	public RNNComponent(String key, String formula, String data, String size, String maxit,
			String seed, String modelVar) {
		this.key = key;
		this.formula = formula;
		this.data = data;
		this.size = size;
		this.maxit = maxit;
		this.seed = seed;
		this.modelVar = modelVar;
	}

	public String getKey() {
		return key;
	}

	public boolean validation() throws Exception {
		if (formula == null || "".equals(formula = formula.trim())) {
			throw new RMException(key + ":  Please imput the Model Formula in NN Model!");
		}
		if (data == null || "".equals(data = data.trim())) {
			throw new RMException(key + ":  Please imput the Train Data in NN Model!");
		}
		if (modelVar == null || "".equals(modelVar = modelVar.trim())) {
			modelVar = "nn_model";
		}
		return true;
	}

	// library(nnet); set.seed(42); nn_model <- nnet(Species ~ ., data = train, size = 5, maxit = 1000, trace = FALSE)
	public String getRCommand(RFlowProperties properties) {
		StringBuffer cmd = new StringBuffer();
		cmd.append("library(nnet)\n");
		cmd.append("set.seed(").append(seed).append(")\n");
		cmd.append(modelVar).append(" <- nnet(").append(formula)
				.append(", data = ").append(data)
				.append(", size = ").append(size)
				.append(", maxit = ").append(maxit)
				.append(", trace = FALSE)");
		return cmd.toString();
	}

	public long holdedMS() {
		return 2000L;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String cmd = getRCommand(properties);
		RMLogger.info(cmd);

		String str = sb.toString();
		if (str != null && str.indexOf("Error") >= 0) {
			RMLogger.warn(str);
			return RComponent.ERROR;
		}
		RMLogger.info(modelVar + " fitted: " + formula + " (size " + size + ", maxit " + maxit + ", seed " + seed + ")");
		return RComponent.SUCEESS;
	}
}
