package com.rm.app.r.component.model;

import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;

/**
 * The recurrent network for the sensor windows: a dense layer over every
 * time step, two LSTM layers, and the softmax output over the activities.
 *
 * <p>The dense step over each time step is the tutorial's own shape — its
 * hand-rolled cell applies a dense layer to every step before the LSTMs see
 * the sequence. The window shape comes from the reshaping cell that precedes
 * this one in the flow.
 *
 * <p>Runs on the keras3 R interface over TensorFlow, the accepted backend
 * pairing. The R and TensorFlow seeds are pinned here: the window order is
 * fixed by the dataset, so the model's weight init is the only random part.
 */
public class RKerasLSTMComponent implements RModelComponent {

	public static final String TYPE_MODEL_KERASLSTM = "model.keraslstm";

	public static final String ATTR_KL_DENSE_UNITS = "ATTR_KL_DENSE_UNITS";
	public static final String ATTR_KL_UNITS = "ATTR_KL_UNITS";
	public static final String ATTR_KL_L2 = "ATTR_KL_L2";
	public static final String ATTR_KL_LEARNING_RATE = "ATTR_KL_LEARNING_RATE";
	public static final String ATTR_KL_EPOCHS = "ATTR_KL_EPOCHS";
	public static final String ATTR_KL_BATCH_SIZE = "ATTR_KL_BATCH_SIZE";
	public static final String ATTR_KL_SEED = "ATTR_KL_SEED";

	/** Marks the payload line inside the console echo. */
	private static final String MARKER = "RMLSLSTM|";

	private String key;

	private String denseUnits;

	private String units;

	private String l2;

	private String learningRate;

	private String epochs;

	private String batchSize;

	private String seed;

	public RKerasLSTMComponent(String key, String denseUnits, String units,
			String l2, String learningRate, String epochs, String batchSize,
			String seed) {
		this.key = key;
		this.denseUnits = denseUnits;
		this.units = units;
		this.l2 = l2;
		this.learningRate = learningRate;
		this.epochs = epochs;
		this.batchSize = batchSize;
		this.seed = seed;
	}

	public String getKey() {
		return key;
	}

	public boolean validation() throws Exception {
		if (denseUnits == null || "".equals(denseUnits = denseUnits.trim())) {
			denseUnits = "64";
		}
		if (units == null || "".equals(units = units.trim())) {
			units = "64";
		}
		if (l2 == null || "".equals(l2 = l2.trim())) {
			l2 = "0.0015";
		}
		if (learningRate == null || "".equals(learningRate = learningRate.trim())) {
			learningRate = "0.0025";
		}
		if (epochs == null || "".equals(epochs = epochs.trim())) {
			epochs = "50";
		}
		if (batchSize == null || "".equals(batchSize = batchSize.trim())) {
			batchSize = "1024";
		}
		if (seed == null || "".equals(seed = seed.trim())) {
			seed = "42";
		}
		return true;
	}

	/**
	 * The stack: the dense layer over every step, the LSTM pair with the L2
	 * regularizer, and the softmax output. The window shape is read from the
	 * reshaping cell's variables.
	 */
	public String getRCommand(RFlowProperties properties) {
		StringBuilder c = new StringBuilder();
		c.append("library(keras3)\n");
		c.append("set.seed(").append(seed).append(")\n");
		c.append("tensorflow::set_random_seed(").append(seed).append(")\n");
		c.append("inputs <- keras_input(shape = c(har_window, har_axes))\n");
		// the stack is ONE statement: a trailing %>% at a line end chains
		// into the NEXT statement, leaving the model half built
		c.append("outputs <- inputs %>% layer_dense(units = ").append(denseUnits)
				.append(", activation = 'relu') %>% layer_lstm(units = ").append(units)
				.append(", return_sequences = TRUE, kernel_regularizer = regularizer_l2(")
				.append(l2).append(")) %>% layer_lstm(units = ").append(units)
				.append(", kernel_regularizer = regularizer_l2(").append(l2)
				.append(")) %>% layer_dense(units = har_classes, activation = 'softmax')\n");
		c.append("model <- keras_model(inputs = inputs, outputs = outputs)\n");
		c.append("model %>% compile(loss = 'categorical_crossentropy', optimizer = optimizer_adam(learning_rate = ")
				.append(learningRate).append("), metrics = 'accuracy')\n");
		c.append("history <- model %>% fit(X_train, y_train_oh, epochs = ").append(epochs)
				.append(", batch_size = ").append(batchSize)
				.append(", validation_data = list(X_test, y_test_oh), verbose = 0)\n");
		// the keras3 training-history object keeps the per-epoch series under
		// $metrics — there is no $history field
		c.append("cat(paste0('").append(MARKER).append("', tail(as.numeric(history$metrics$loss), 1), '|', ")
				.append("tail(as.numeric(history$metrics$accuracy), 1), '|', ")
				.append("tail(as.numeric(history$metrics$val_accuracy), 1)))\n");
		return c.toString();
	}

	public long holdedMS() {
		return 300000L;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String str = sb == null ? "" : sb.toString();
		int marker = str.lastIndexOf(MARKER);
		if (marker < 0) {
			RMLogger.warn("keras lstm: no training history to report (" + key + ")");
			return RComponent.SUCEESS;
		}
		String payload = str.substring(marker + MARKER.length());
		int newline = payload.indexOf('\n');
		if (newline >= 0) {
			payload = payload.substring(0, newline);
		}
		String[] parts = payload.trim().split("\\|");
		if (parts.length >= 3) {
			RMLogger.info("keras lstm training done: final loss " + parts[0].trim()
					+ ", final training accuracy " + parts[1].trim()
					+ ", final held-out accuracy " + parts[2].trim());
		}
		return RComponent.SUCEESS;
	}
}
