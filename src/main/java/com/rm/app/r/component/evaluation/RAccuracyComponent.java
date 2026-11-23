package com.rm.app.r.component.evaluation;

import javax.swing.JOptionPane;

import com.rm.app.exception.RMException;
import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.util.LogicUtil;

public class RAccuracyComponent implements REVComponent {

	public static final String TYPE_EVALUATION_ACCURACY = "evaluation.accuracy";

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

	/** the logic expression the measured accuracy must satisfy (e.g. ">=0.90") */
	private String accExpress;

	public RAccuracyComponent(String key, String pred, String refData, String refVar, String accExpress) {
		this.key = key;
		this.pred = pred;
		this.refData = refData;
		this.refVar = refVar;
		this.accExpress = accExpress;
	}

	public String getKey() {
		return key;
	}

	public boolean validation() throws Exception {
		if (accExpress == null || "".equals(accExpress = accExpress.trim())
				|| !LogicUtil.validExpression(accExpress)) {
			throw new RMException("Logic Function of " + key + " is incorrect!");
		}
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

	// caret::confusionMatrix(pred_class, test$Species)$overall[["Accuracy"]]
	public String getRCommand(RFlowProperties properties) {
		return "caret::confusionMatrix(" + pred + ", " + refData + "$" + refVar + ")$overall[[\"Accuracy\"]]";
	}

	public long holdedMS() {
		return 1500L;
	}

	// the console answers "[1] <accuracy>" — e.g. [1] 0.9777778
	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String cmd = getRCommand(properties);
		RMLogger.info(cmd);

		boolean ret = false;
		String str = sb.toString().trim();
		// The command itself contains [["Accuracy"]] brackets and the
		// console echoes the command before the "[1] <value>" output, so
		// the value sits after the LAST bracket.
		int index = str.lastIndexOf("]");
		if (index != -1) {
			String accstr = str.substring(index + 1).trim();
			ret = LogicUtil.checkLogicByExpression(accstr, accExpress);
			if (ret) {
				RMLogger.info("Accuracy: " + accstr + " " + accExpress + "  is " + ret + "!");
			} else {
				RMLogger.warn("Accuracy: " + accstr + " " + accExpress + "  is " + ret + "!");
				JOptionPane.showMessageDialog(null,
						"Accuracy does not pass, please modify your model specification for step Model.");
			}
		} else {
			RMLogger.info(str);
		}
		return ret ? RComponent.SUCEESS : RComponent.ERROR;
	}
}
