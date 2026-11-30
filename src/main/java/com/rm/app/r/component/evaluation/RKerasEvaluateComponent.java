package com.rm.app.r.component.evaluation;

import javax.swing.JOptionPane;

import com.rm.app.exception.RMException;
import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;
import com.rm.app.util.LogicUtil;

/**
 * The keras model's evaluate() result as a thresholdable accuracy row, with
 * the loss and accuracy stated in the display window.
 */
public class RKerasEvaluateComponent implements REVComponent {

	public static final String TYPE_EVALUATION_KERAS_ACC = "evaluation.kerasacc";

	public static final String ATTR_EVALUATION_KERAS_ACC_EXPRESS =
			"ATTR_EVALUATION_KERAS_ACC_EXPRESS";

	/** Marks the payload line inside the console echo. */
	private static final String MARKER = "RMLSKE|";

	private String key;

	private String accExpress;

	public RKerasEvaluateComponent(String key, String accExpress) {
		this.key = key;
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
		return true;
	}

	/** The keras3 evaluate() result is a named list: loss first, then the metrics. */
	public String getRCommand(RFlowProperties properties) {
		StringBuilder c = new StringBuilder();
		c.append("keras_eval <- tryCatch(model %>% evaluate(as.matrix(X_test), y_test, verbose = 0), error = function(e) paste('KERASERR:', conditionMessage(e)))\n");
		c.append("cat(paste0('").append(MARKER).append("', keras_eval$loss, '|', ")
				.append("keras_eval$accuracy))\n");
		return c.toString();
	}

	public long holdedMS() {
		return 3000L;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String str = sb == null ? "" : sb.toString();
		int marker = str.lastIndexOf(MARKER);
		if (marker < 0) {
			RMLogger.warn("keras evaluate: no result to report (" + key + ")");
			return RComponent.SUCEESS;
		}
		String payload = str.substring(marker + MARKER.length());
		int newline = payload.indexOf('\n');
		if (newline >= 0) {
			payload = payload.substring(0, newline);
		}
		payload = payload.trim();
		String[] parts = payload.split("\\|");
		if (parts.length < 2) {
			RMLogger.warn("keras evaluate: unreadable result (" + key + ")");
			return RComponent.SUCEESS;
		}
		String loss = parts[0].trim();
		String accuracy = parts[1].trim();

		boolean ret = LogicUtil.checkLogicByExpression(accuracy, accExpress);
		if (ret) {
			RMLogger.info("Accuracy: " + accuracy + " " + accExpress + "  is " + ret + "!");
		} else {
			RMLogger.warn("Accuracy: " + accuracy + " " + accExpress + "  is " + ret + "!");
			JOptionPane.showMessageDialog(null,
					"Accuracy does not pass, please modify your model specification for step Model.");
		}

		StringBuilder summary = new StringBuilder();
		summary.append("Model explanation - keras MLP\n\n");
		summary.append("Evaluate (held-out 30%):\n");
		summary.append("  Loss:     ").append(loss).append("\n");
		summary.append("  Accuracy: ").append(accuracy).append("\n");
		TextWindow.info.add(summary.toString());
		RMLogger.info(summary.toString());
		return RComponent.SUCEESS;
	}
}
