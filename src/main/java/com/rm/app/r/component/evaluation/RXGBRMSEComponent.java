package com.rm.app.r.component.evaluation;

import javax.swing.JOptionPane;

import com.rm.app.exception.RMException;
import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.util.LogicUtil;

/**
 * The held-out RMSE of a regression flow, as a thresholdable evaluation row.
 */
public class RXGBRMSEComponent implements REVComponent {

	public static final String TYPE_EVALUATION_XGB_RMSE = "evaluation.xgbrmse";

	public static final String ATTR_EVALUATION_XGB_PRED = "ATTR_EVALUATION_XGB_PRED";
	public static final String ATTR_EVALUATION_XGB_TEST = "ATTR_EVALUATION_XGB_TEST";
	public static final String ATTR_EVALUATION_XGB_TARGET = "ATTR_EVALUATION_XGB_TARGET";

	private String key;

	private String pred;

	private String test;

	private String target;

	private String rmseExpress;

	public RXGBRMSEComponent(String key, String pred, String test,
			String target, String rmseExpress) {
		this.key = key;
		this.pred = pred;
		this.test = test;
		this.target = target;
		this.rmseExpress = rmseExpress;
	}

	public String getKey() {
		return key;
	}

	public boolean validation() throws Exception {
		if (rmseExpress == null || "".equals(rmseExpress = rmseExpress.trim())
				|| !LogicUtil.validExpression(rmseExpress)) {
			throw new RMException("Logic Function of " + key + " is incorrect!");
		}
		if (pred == null || "".equals(pred = pred.trim())) {
			pred = "xgb_pred";
		}
		if (test == null || "".equals(test = test.trim())) {
			test = "xgb_test";
		}
		if (target == null || "".equals(target = target.trim())) {
			target = "Item_Outlet_Sales";
		}
		return true;
	}

	public String getRCommand(RFlowProperties properties) {
		return "sqrt(mean((" + pred + " - " + test + "$'" + target + "')^2))";
	}

	public long holdedMS() {
		return 1500L;
	}

	// the console answers "[1] <rmse>"
	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String cmd = getRCommand(properties);
		RMLogger.info(cmd);

		boolean ret = false;
		String str = sb.toString().trim();
		int index = str.lastIndexOf("]");
		if (index != -1) {
			String val = str.substring(index + 1).trim();
			ret = LogicUtil.checkLogicByExpression(val, rmseExpress);
			if (ret) {
				RMLogger.info("RMSE: " + val + " " + rmseExpress + "  is " + ret + "!");
			} else {
				RMLogger.warn("RMSE: " + val + " " + rmseExpress + "  is " + ret + "!");
				JOptionPane.showMessageDialog(null,
						"RMSE does not pass, please modify your model specification for step Model.");
			}
		} else {
			RMLogger.info(str);
		}
		return ret ? RComponent.SUCEESS : RComponent.ERROR;
	}
}
