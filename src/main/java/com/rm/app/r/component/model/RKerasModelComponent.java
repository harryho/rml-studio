package com.rm.app.r.component.model;

import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;

/**
 * The keras sequential builder: the layer stack, compile, fit with
 * validation data, and the training-history plot drawn into the flow's PNG.
 *
 * <p>Runs on the keras3 R interface over TensorFlow, the accepted backend
 * pairing. The R and TensorFlow seeds are pinned by the split component that
 * precedes this one in the flow.
 */
public class RKerasModelComponent implements RModelComponent {

	public static final String TYPE_MODEL_KERAS = "model.keras";

	public static final String ATTR_KM_HIDDEN = "ATTR_KM_HIDDEN";
	public static final String ATTR_KM_LEARNING_RATE = "ATTR_KM_LEARNING_RATE";
	public static final String ATTR_KM_EPOCHS = "ATTR_KM_EPOCHS";
	public static final String ATTR_KM_BATCH_SIZE = "ATTR_KM_BATCH_SIZE";

	/** Marks the payload line inside the console echo. */
	private static final String MARKER = "RMLSKM|";

	private String key;

	private String hidden;

	private String learningRate;

	private String epochs;

	private String batchSize;

	public RKerasModelComponent(String key, String hidden,
			String learningRate, String epochs, String batchSize) {
		this.key = key;
		this.hidden = hidden;
		this.learningRate = learningRate;
		this.epochs = epochs;
		this.batchSize = batchSize;
	}

	public String getKey() {
		return key;
	}

	public boolean validation() throws Exception {
		if (hidden == null || "".equals(hidden = hidden.trim())) {
			hidden = "64,32";
		}
		if (learningRate == null || "".equals(learningRate = learningRate.trim())) {
			learningRate = "0.001";
		}
		if (epochs == null || "".equals(epochs = epochs.trim())) {
			epochs = "50";
		}
		if (batchSize == null || "".equals(batchSize = batchSize.trim())) {
			batchSize = "32";
		}
		return true;
	}

	/**
	 * The layers come from the hidden-units spec ("64,32" -> two ReLU
	 * layers), the sigmoid output is fixed (binary classification), and the
	 * training history is drawn into the flow's PNG as loss and accuracy
	 * lines.
	 */
	public String getRCommand(RFlowProperties properties) {
		StringBuilder c = new StringBuilder();
		c.append("library(keras3)\n");
		// the dense stack is ONE statement: a trailing %>% at a line end
		// chains into the NEXT statement (the compile), leaving the model
		// uncompiled — each line must be complete
		c.append("model <- keras_model_sequential(input_shape = c(ncol(X_train)))\n");
		StringBuilder stack = new StringBuilder("model <- model %>% ");
		String[] units = hidden.split(",");
		for (String u : units) {
			stack.append("keras3::layer_dense(units = ").append(u.trim())
					.append(", activation = 'relu') %>% ");
		}
		stack.append("keras3::layer_dense(units = 1, activation = 'sigmoid')");
		c.append(stack).append("\n");
		c.append("model %>% compile(loss = 'binary_crossentropy', optimizer = optimizer_adam(learning_rate = ")
				.append(learningRate).append("), metrics = 'accuracy')\n");
		c.append("history <- model %>% fit(as.matrix(X_train), y_train, epochs = ").append(epochs)
				.append(", batch_size = ").append(batchSize)
				.append(", validation_data = list(as.matrix(X_test), y_test), verbose = 0)\n");

		String png = properties.getPngFile();
		c.append("png(filename = '").append(png)
				.append("', width = 480, height = 480, pointsize = 12, bg = 'white')\n");
		// the keras3 training-history object keeps the per-epoch series under
		// $metrics — there is no $history field, and a NULL series leaves the
		// plot with no finite x limits
		c.append("plot(as.numeric(history$metrics$loss), type = 'l', col = 'blue', ylab = 'loss', xlab = 'epoch', main = 'training history')\n");
		c.append("lines(as.numeric(history$metrics$accuracy), col = 'green')\n");

		c.append("cat(paste0('").append(MARKER).append("', tail(as.numeric(history$metrics$loss), 1), '|', ")
				.append("tail(as.numeric(history$metrics$accuracy), 1)))\n");
		return c.toString();
	}

	public long holdedMS() {
		return 30000L;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String str = sb == null ? "" : sb.toString();
		int marker = str.lastIndexOf(MARKER);
		if (marker < 0) {
			RMLogger.warn("keras: no training history to report (" + key + ")");
			return RComponent.SUCEESS;
		}
		String payload = str.substring(marker + MARKER.length());
		int newline = payload.indexOf('\n');
		if (newline >= 0) {
			payload = payload.substring(0, newline);
		}
		String[] parts = payload.trim().split("\\|");
		if (parts.length >= 2) {
			RMLogger.info("keras training done: final loss " + parts[0].trim()
					+ ", final accuracy " + parts[1].trim());
		}
		return RComponent.SUCEESS;
	}
}
