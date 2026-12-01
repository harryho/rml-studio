package com.rm.app.r.component.evaluation;

import javax.swing.JOptionPane;

import com.rm.app.exception.RMException;
import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;
import com.rm.app.util.LogicUtil;

/**
 * The keras model's evaluate() result as a thresholdable row, with the
 * measured numbers stated in the display window.
 *
 * <p>Two tasks: the classification row thresholds the accuracy; the regression
 * row thresholds the RMSE and states the MSE, the MAE and the MAPE beside it.
 */
public class RKerasEvaluateComponent implements REVComponent {

	public static final String TYPE_EVALUATION_KERAS_ACC = "evaluation.kerasacc";

	public static final String ATTR_EVALUATION_KERAS_ACC_EXPRESS =
			"ATTR_EVALUATION_KERAS_ACC_EXPRESS";

	public static final String ATTR_EVALUATION_KERAS_TASK =
			"ATTR_EVALUATION_KERAS_TASK";

	public static final String TASK_CLASSIFICATION = "classification";
	public static final String TASK_REGRESSION = "regression";

	/** Marks the payload line inside the console echo. */
	private static final String MARKER = "RMLSKE|";

	private String key;

	private String accExpress;

	private String task;

	public RKerasEvaluateComponent(String key, String accExpress, String task) {
		this.key = key;
		this.accExpress = accExpress;
		this.task = task;
	}

	public String getKey() {
		return key;
	}

	public boolean validation() throws Exception {
		if (accExpress == null || "".equals(accExpress = accExpress.trim())
				|| !LogicUtil.validExpression(accExpress)) {
			throw new RMException("Logic Function of " + key + " is incorrect!");
		}
		if (task == null || "".equals(task = task.trim())) {
			task = TASK_CLASSIFICATION;
		}
		if (!TASK_CLASSIFICATION.equalsIgnoreCase(task)
				&& !TASK_REGRESSION.equalsIgnoreCase(task)) {
			throw new RMException(key
					+ ":  Task must be classification or regression!");
		}
		return true;
	}

	/** True when the evaluated network predicts a continuous target. */
	public boolean isRegression() {
		return TASK_REGRESSION.equalsIgnoreCase(task);
	}

	/**
	 * The keras3 evaluate() result is a named list: the loss first, then the
	 * metrics. The regression task adds the root mean squared error, the
	 * thresholded number.
	 */
	public String getRCommand(RFlowProperties properties) {
		StringBuilder c = new StringBuilder();
		c.append("keras_eval <- tryCatch(model %>% evaluate(as.matrix(X_test), y_test, verbose = 0), error = function(e) paste('KERASERR:', conditionMessage(e)))\n");
		if (isRegression()) {
			c.append("cat(paste0('").append(MARKER).append("', keras_eval$loss, '|', ")
					.append("keras_eval$mae, '|', keras_eval$mape, '|', ")
					.append("sqrt(as.numeric(keras_eval$loss)), '|', nrow(X_test)))\n");
		} else {
			c.append("cat(paste0('").append(MARKER).append("', keras_eval$loss, '|', ")
					.append("keras_eval$accuracy, '|', nrow(X_test)))\n");
		}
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

		StringBuilder summary = new StringBuilder();
		String measured;
		String label;
		if (isRegression()) {
			if (parts.length < 4) {
				RMLogger.warn("keras evaluate: unreadable result (" + key + ")");
				return RComponent.SUCEESS;
			}
			measured = parts[3].trim();
			label = "RMSE";
			summary.append("Model explanation - keras regression MLP\n\n");
			summary.append("Evaluate (held-out ").append(rows(parts)).append("):\n");
			summary.append("  MSE:  ").append(parts[0].trim()).append("\n");
			summary.append("  MAE:  ").append(parts[1].trim()).append("\n");
			summary.append("  MAPE: ").append(parts[2].trim()).append("\n");
			summary.append("  RMSE: ").append(measured).append("\n");
		} else {
			measured = parts[1].trim();
			label = "Accuracy";
			summary.append("Model explanation - keras MLP\n\n");
			summary.append("Evaluate (held-out ").append(rows(parts)).append("):\n");
			summary.append("  Loss:     ").append(parts[0].trim()).append("\n");
			summary.append("  Accuracy: ").append(measured).append("\n");
		}

		boolean ret = LogicUtil.checkLogicByExpression(measured, accExpress);
		if (ret) {
			RMLogger.info(label + ": " + measured + " " + accExpress + "  is " + ret + "!");
		} else {
			RMLogger.warn(label + ": " + measured + " " + accExpress + "  is " + ret + "!");
			if (!java.awt.GraphicsEnvironment.isHeadless()) {
				JOptionPane.showMessageDialog(null, label
						+ " does not pass, please modify your model specification for step Model.");
			}
		}

		TextWindow.info.add(summary.toString());
		RMLogger.info(summary.toString());
		return RComponent.SUCEESS;
	}

	/** The held-out row count the payload carries, when it has one. */
	private static String rows(String[] parts) {
		if (parts.length < 3) {
			return "test set";
		}
		return parts[parts.length - 1].trim() + " rows";
	}
}
