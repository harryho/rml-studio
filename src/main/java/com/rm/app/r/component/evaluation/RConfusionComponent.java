package com.rm.app.r.component.evaluation;

import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;

public class RConfusionComponent implements REVComponent {

	public static final String TYPE_EVALUATION_CONFUSION = "evaluation.confusion";

	public static final String ATTR_EVAL_PRED = "ATTR_EVAL_PRED";
	public static final String ATTR_EVAL_REF_DATA = "ATTR_EVAL_REF_DATA";
	public static final String ATTR_EVAL_REF_VAR = "ATTR_EVAL_REF_VAR";

	private String key;

	/** the predicted class vector (e.g. pred_class) */
	private String pred;

	/** the held-out reference frame (e.g. test) */
	private String refData;

	/** the reference class column in the frame (e.g. Species) */
	private String refVar;

	public RConfusionComponent(String key, String pred, String refData, String refVar) {
		this.key = key;
		this.pred = pred;
		this.refData = refData;
		this.refVar = refVar;
	}

	public String getKey() {
		return key;
	}

	public boolean validation() throws Exception {
		if (pred == null || "".equals(pred = pred.trim())) {
			pred = "pred_class";
		}
		if (refData == null || "".equals(refData = refData.trim())) {
			refData = "test";
		}
		if (refVar == null || "".equals(refVar = refVar.trim())) {
			refVar = "Species";
		}
		return true;
	}

	// caret::confusionMatrix(pred_class, test$Species)$table
	public String getRCommand(RFlowProperties properties) {
		return "caret::confusionMatrix(" + pred + ", " + refData + "$" + refVar + ")$table";
	}

	public long holdedMS() {
		return 1500L;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String cmd = getRCommand(properties);
		RMLogger.info(cmd);

		String str = sb.toString();
		if (str != null && str.indexOf("Error") >= 0) {
			RMLogger.warn(str);
			return RComponent.ERROR;
		}
		// the confusion table over the held-out classes — logged whole
		RMLogger.info("Confusion matrix (prediction vs reference):\n" + str);
		return RComponent.SUCEESS;
	}
}
