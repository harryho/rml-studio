package com.rm.app.r.component.explanation;

import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;

/**
 * Explains what a model-family flow measured: the accuracy and the confusion
 * table, with the model, the reference and the prediction named.
 *
 * <p>The measurement is taken in R at explanation time, so the display cannot
 * state something the flow did not produce. The command prints one
 * marker-delimited line; the callback reads it after the LAST marker (the
 * command itself contains the marker, and the console echoes the command
 * before its output) and formats the summary.
 */
public class RModelExComponent implements REXComponent {

	public static final String TYPE_EXPLANATION_MODEL = "explanation.model";

	/** Marks the payload line inside the console echo. */
	private static final String MARKER = "RMLS|";

	private String key;

	private String pred;

	private String refData;

	private String refVar;

	private String modelVar;

	public RModelExComponent(String key, String pred, String refData,
			String refVar, String modelVar) {
		this.key = key;
		this.pred = pred;
		this.refData = refData;
		this.refVar = refVar;
		this.modelVar = modelVar;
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
		if (modelVar == null || "".equals(modelVar = modelVar.trim())) {
			modelVar = "nn_model";
		}
		return true;
	}

	/**
	 * One line: the confusion matrix is computed once and printed as
	 * accuracy | dimensions | row labels | column labels | counts (column
	 * major, the order R stores a matrix in).
	 */
	public String getRCommand(RFlowProperties properties) {
		String cm = "caret::confusionMatrix(" + pred + ", " + refData + "$"
				+ refVar + ")";
		return "cm <- " + cm + "; cat(paste0('" + MARKER
				+ "', as.numeric(cm$overall[['Accuracy']]), '|', "
				+ "paste(dim(cm$table), collapse='x'), '|', "
				+ "paste(rownames(cm$table), collapse=','), '|', "
				+ "paste(colnames(cm$table), collapse=','), '|', "
				+ "paste(as.vector(cm$table), collapse=',')))";
	}

	public long holdedMS() {
		return 1000L;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String str = sb == null ? "" : sb.toString();
		int marker = str.lastIndexOf(MARKER);
		if (marker < 0) {
			RMLogger.warn("Model explanation: nothing measured to explain ("
					+ key + ")");
			return RComponent.SUCEESS;
		}
		String payload = str.substring(marker + MARKER.length());
		int newline = payload.indexOf('\n');
		if (newline >= 0) {
			payload = payload.substring(0, newline);
		}
		payload = payload.trim();

		String summary = format(payload);
		if (summary == null) {
			RMLogger.warn("Model explanation: unreadable measurement ("
					+ key + ")");
			return RComponent.SUCEESS;
		}
		TextWindow.info.add(summary);
		RMLogger.info(summary);
		return RComponent.SUCEESS;
	}

	/** Builds the display text from the payload; null when it does not parse. */
	private String format(String payload) {
		String[] parts = payload.split("\\|");
		if (parts.length < 5) {
			return null;
		}
		double accuracy;
		int rows;
		int columns;
		try {
			accuracy = Double.parseDouble(parts[0].trim());
			String[] dims = parts[1].trim().split("x");
			rows = Integer.parseInt(dims[0].trim());
			columns = Integer.parseInt(dims[1].trim());
		} catch (RuntimeException e) {
			return null;
		}
		String[] rowLabels = parts[2].trim().split(",");
		String[] columnLabels = parts[3].trim().split(",");
		String[] values = parts[4].trim().split(",");
		if (values.length != rows * columns || rowLabels.length != rows
				|| columnLabels.length != columns) {
			return null;
		}

		int total = 0;
		int correct = 0;
		for (int i = 0; i < values.length; i++) {
			int count;
			try {
				count = Integer.parseInt(values[i].trim());
			} catch (RuntimeException e) {
				return null;
			}
			total += count;
			if (i / rows == i % rows) {
				correct += count;
			}
		}

		StringBuilder text = new StringBuilder();
		text.append("Model explanation - ").append(modelVar).append("\n\n");
		text.append("Reference: ").append(refData).append("$").append(refVar)
				.append("    Prediction: ").append(pred).append("\n");
		text.append("Accuracy: ").append(accuracy).append("  (").append(correct)
				.append(" of ").append(total).append(" correct)\n\n");
		text.append("Confusion matrix (rows = predicted, columns = reference):\n");

		StringBuilder header = new StringBuilder("                ");
		for (int c = 0; c < columns; c++) {
			header.append(pad(columnLabels[c], 12));
		}
		text.append(header).append("\n");
		for (int r = 0; r < rows; r++) {
			text.append("  ").append(pad(rowLabels[r], 12));
			for (int c = 0; c < columns; c++) {
				// R stores a matrix column major: column c, row r.
				text.append(pad(values[c * rows + r].trim(), 12));
			}
			text.append("\n");
		}
		return text.toString();
	}

	private static String pad(String value, int width) {
		StringBuilder padded = new StringBuilder(value);
		while (padded.length() < width) {
			padded.append(' ');
		}
		return padded.toString();
	}
}
