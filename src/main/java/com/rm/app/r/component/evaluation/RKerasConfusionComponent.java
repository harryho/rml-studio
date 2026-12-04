package com.rm.app.r.component.evaluation;

import javax.swing.JOptionPane;

import com.rm.app.exception.RMException;
import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;
import com.rm.app.util.LogicUtil;

/**
 * The measured outcome of a recurrent classifier: the confusion table over the
 * activities, the accuracy it implies, and the heatmap of the table.
 *
 * <p>The accuracy is the thresholded number; the table is stated in the
 * display window beside it, and the heatmap is drawn into the flow's PNG.
 */
public class RKerasConfusionComponent implements REVComponent {

	public static final String TYPE_EVALUATION_KERAS_CONFUSION =
			"evaluation.kerasconf";

	public static final String ATTR_EVALUATION_KERAS_CONF_EXPRESS =
			"ATTR_EVALUATION_KERAS_CONF_EXPRESS";

	/** Marks the payload line inside the console echo. */
	private static final String MARKER = "RMLSCF|";

	private String key;

	private String accExpress;

	public RKerasConfusionComponent(String key, String accExpress) {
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

	/**
	 * The predictions become the class columns of the confusion table; the
	 * accuracy is the share of the diagonal. The measurement is printed before
	 * the heatmap is drawn, so a drawing failure cannot lose it.
	 */
	public String getRCommand(RFlowProperties properties) {
		StringBuilder c = new StringBuilder();
		c.append("y_pred <- max.col(model %>% predict(X_test, verbose = 0))\n");
		c.append("har_cm <- table(y_test, y_pred)\n");
		c.append("har_acc <- sum(diag(har_cm)) / sum(har_cm)\n");
		c.append("cat(paste0('").append(MARKER).append("', har_acc, '|', ")
				.append("har_classes, '|', paste(as.vector(har_cm), collapse = ',')))\n");
		c.append("png(filename = '").append(properties.getPngFile())
				.append("', width = 480, height = 480, pointsize = 12, bg = 'white')\n");
		c.append("cm <- as.matrix(har_cm)\n");
		c.append("gx <- (1:har_classes - 0.5) / har_classes\n");
		c.append("gy <- gx\n");
		c.append("image(gx, gy, cm[har_classes:1, ], col = colorRampPalette(c('white', '#6baed6'))(12), axes = FALSE, xlab = 'predicted activity', ylab = 'true activity')\n");
		c.append("axis(1, at = gx, labels = 1:har_classes)\n");
		c.append("axis(2, at = gy, labels = har_classes:1)\n");
		c.append("for (i in 1:har_classes) for (j in 1:har_classes) text(gx[j], gy[har_classes + 1 - i], cm[i, j], cex = 0.8)\n");
		c.append("box()\n");
		return c.toString();
	}

	public long holdedMS() {
		return 60000L;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String str = sb == null ? "" : sb.toString();
		int marker = str.lastIndexOf(MARKER);
		if (marker < 0) {
			RMLogger.warn("keras confusion: no result to report (" + key + ")");
			return RComponent.SUCEESS;
		}
		String payload = str.substring(marker + MARKER.length());
		int newline = payload.indexOf('\n');
		if (newline >= 0) {
			payload = payload.substring(0, newline);
		}
		payload = payload.trim();
		String[] parts = payload.split("\\|");
		if (parts.length < 3) {
			RMLogger.warn("keras confusion: unreadable result (" + key + ")");
			return RComponent.SUCEESS;
		}
		String accuracy = parts[0].trim();
		int classes;
		try {
			classes = Integer.parseInt(parts[1].trim());
		} catch (NumberFormatException e) {
			RMLogger.warn("keras confusion: unreadable result (" + key + ")");
			return RComponent.SUCEESS;
		}
		String[] counts = parts[2].trim().split(",");
		if (counts.length != classes * classes) {
			RMLogger.warn("keras confusion: unreadable result (" + key + ")");
			return RComponent.SUCEESS;
		}

		boolean ret = LogicUtil.checkLogicByExpression(accuracy, accExpress);
		if (ret) {
			RMLogger.info("Accuracy: " + accuracy + " " + accExpress + "  is " + ret + "!");
		} else {
			RMLogger.warn("Accuracy: " + accuracy + " " + accExpress + "  is " + ret + "!");
			if (!java.awt.GraphicsEnvironment.isHeadless()) {
				JOptionPane.showMessageDialog(null,
						"Accuracy does not pass, please modify your model specification for step Model.");
			}
		}

		StringBuilder summary = new StringBuilder();
		summary.append("Model explanation - keras LSTM\n\n");
		summary.append("Held-out windows: ").append(total(counts)).append("\n");
		summary.append("Accuracy: ").append(accuracy).append("  (").append(correct(counts, classes))
				.append(" of ").append(total(counts)).append(" correct)\n\n");
		summary.append("Confusion matrix (rows = true activity, columns = predicted activity):\n");
		StringBuilder header = new StringBuilder("        ");
		for (int c = 1; c <= classes; c++) {
			header.append(pad(String.valueOf(c), 8));
		}
		summary.append(header).append("\n");
		for (int r = 1; r <= classes; r++) {
			summary.append(pad(String.valueOf(r), 8));
			for (int c = 1; c <= classes; c++) {
				// R stores a matrix column major: column c, row r.
				summary.append(pad(counts[(c - 1) * classes + (r - 1)].trim(), 8));
			}
			summary.append("\n");
		}
		TextWindow.info.add(summary.toString());
		RMLogger.info(summary.toString());
		return RComponent.SUCEESS;
	}

	private static int total(String[] counts) {
		int sum = 0;
		for (String count : counts) {
			try {
				sum += Integer.parseInt(count.trim());
			} catch (NumberFormatException e) {
				// a count that is not a number contributes nothing to the sum
			}
		}
		return sum;
	}

	private static int correct(String[] counts, int classes) {
		int sum = 0;
		for (int i = 0; i < counts.length; i++) {
			if (i / classes == i % classes) {
				try {
					sum += Integer.parseInt(counts[i].trim());
				} catch (NumberFormatException e) {
					// a count that is not a number contributes nothing
				}
			}
		}
		return sum;
	}

	private static String pad(String value, int width) {
		StringBuilder padded = new StringBuilder(value);
		while (padded.length() < width) {
			padded.append(' ');
		}
		return padded.toString();
	}
}
