package com.rm.app.r.component.model;

import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;

public class RPredictComponent implements RModelComponent {

	public static final String ATTR_PREDICT_MODEL_VAR = "ATTR_PREDICT_MODEL_VAR";
	public static final String ATTR_PREDICT_NEWDATA = "ATTR_PREDICT_NEWDATA";
	public static final String ATTR_PREDICT_OUTPUT = "ATTR_PREDICT_OUTPUT";

	private String key;

	private String modelVar;

	private String newData;

	private String output;

	public RPredictComponent(String key, String modelVar, String newData, String output) {
		this.key = key;
		this.modelVar = modelVar;
		this.newData = newData;
		this.output = output;
	}

	public String getKey() {
		return key;
	}

	public boolean validation() throws Exception {
		if (modelVar == null || "".equals(modelVar = modelVar.trim())) {
			modelVar = "nn_model";
		}
		if (newData == null || "".equals(newData = newData.trim())) {
			newData = "test";
		}
		if (output == null || "".equals(output = output.trim())) {
			output = "pred_class";
		}
		return true;
	}

	// pred_class <- factor(predict(nn_model, newdata = test, type = "class"),
	//                      levels = nn_model$lev)
	// factor(..., levels = model$lev) is load-bearing: nnet 7.3-21 on R 4.6
	// (the pinned app-side environment) returns a CHARACTER vector from
	// predict(type="class"), while the era contract and the downstream
	// evaluation components (caret::confusionMatrix) require a factor with
	// the model's levels. On older R the outer factor() is a no-op.
	// CAP-T1 fix, lead, 2026-11-22.
	public String getRCommand(RFlowProperties properties) {
		return output + " <- factor(predict(" + modelVar + ", newdata = " + newData
				+ ", type = \"class\"), levels = " + modelVar + "$lev)";
	}

	public long holdedMS() {
		return 1000L;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String cmd = getRCommand(properties);
		RMLogger.info(cmd);

		String str = sb.toString();
		if (str != null && str.indexOf("Error") >= 0) {
			RMLogger.warn(str);
			return RComponent.ERROR;
		}
		RMLogger.info(output + " vector created from " + modelVar + " over " + newData);
		return RComponent.SUCEESS;
	}
}
