package com.rm.app.r.component.model;

import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;

/**
 * The neuralnet model: trains on the training frame, predicts the held-out
 * frame, decodes the probability matrix into a class factor, and draws the
 * network's architecture.
 *
 * <p>A factor target needs no manual encoding: neuralnet gives one output
 * neuron per level. The prediction side decodes the probability matrix
 * with {@code max.col} back to the species names, as a factor carrying the
 * reference's levels, so the metric and explanation components can consume
 * it unchanged.
 */
public class RNeuralnetComponent implements RModelComponent {

	public static final String TYPE_MODEL_NEURALNET = "model.neuralnet";

	public static final String ATTR_NN_FORMULA = "ATTR_NN_FORMULA";
	public static final String ATTR_NN_TRAIN = "ATTR_NN_TRAIN";
	public static final String ATTR_NN_TEST = "ATTR_NN_TEST";
	public static final String ATTR_NN_HIDDEN = "ATTR_NN_HIDDEN";
	public static final String ATTR_NN_THRESHOLD = "ATTR_NN_THRESHOLD";
	public static final String ATTR_NN_STEPMAX = "ATTR_NN_STEPMAX";
	public static final String ATTR_NN_SEED = "ATTR_NN_SEED";
	public static final String ATTR_NN_MODEL_VAR = "ATTR_NN_MODEL_VAR";
	public static final String ATTR_NN_PREDICTION = "ATTR_NN_PREDICTION";
	public static final String ATTR_NN_REFERENCE = "ATTR_NN_REFERENCE";
	public static final String ATTR_NN_REFERENCE_VAR = "ATTR_NN_REFERENCE_VAR";

	/** Marks the payload line inside the console echo. */
	private static final String MARKER = "RMLS|";

	private String key;

	private String formula;

	private String train;

	private String test;

	private String hidden;

	private String threshold;

	private String stepmax;

	private String seed;

	private String modelVar;

	private String prediction;

	private String reference;

	private String referenceVar;

	public RNeuralnetComponent(String key, String formula, String train,
			String test, String hidden, String threshold, String stepmax,
			String seed, String modelVar, String prediction, String reference,
			String referenceVar) {
		this.key = key;
		this.formula = formula;
		this.train = train;
		this.test = test;
		this.hidden = hidden;
		this.threshold = threshold;
		this.stepmax = stepmax;
		this.seed = seed;
		this.modelVar = modelVar;
		this.prediction = prediction;
		this.reference = reference;
		this.referenceVar = referenceVar;
	}

	public String getKey() {
		return key;
	}

	public boolean validation() throws Exception {
		if (formula == null || "".equals(formula = formula.trim())) {
			formula = "Species ~ .";
		}
		if (train == null || "".equals(train = train.trim())) {
			train = "train";
		}
		if (test == null || "".equals(test = test.trim())) {
			test = "test";
		}
		if (hidden == null || "".equals(hidden = hidden.trim())) {
			hidden = "c(4, 2)";
		}
		if (threshold == null || "".equals(threshold = threshold.trim())) {
			threshold = "0.01";
		}
		if (stepmax == null || "".equals(stepmax = stepmax.trim())) {
			stepmax = "1e+06";
		}
		if (seed == null || "".equals(seed = seed.trim())) {
			seed = "42";
		}
		if (modelVar == null || "".equals(modelVar = modelVar.trim())) {
			modelVar = "nn_model";
		}
		if (prediction == null || "".equals(prediction = prediction.trim())) {
			prediction = "nn_pred";
		}
		if (reference == null || "".equals(reference = reference.trim())) {
			reference = "test";
		}
		if (referenceVar == null || "".equals(referenceVar = referenceVar.trim())) {
			referenceVar = "Species";
		}
		return true;
	}

	/**
	 * One chain: encode, train, predict, decode, and draw the architecture.
	 * The class vector is printed as a marker-delimited payload the callback
	 * reads back.
	 */
	public String getRCommand(RFlowProperties properties) {
		StringBuilder cmd = new StringBuilder();
		cmd.append("library(neuralnet)\n");
		cmd.append("set.seed(").append(seed).append(")\n");
		// a factor target needs no manual encoding: neuralnet gives one
		// output neuron per level
		cmd.append(modelVar).append(" <- neuralnet(").append(formula)
				.append(", data = ").append(train).append(", hidden = ")
				.append(hidden).append(", linear.output = FALSE, threshold = ")
				.append(threshold).append(", stepmax = ").append(stepmax)
				.append(")\n");
		cmd.append("nn_result <- neuralnet::compute(").append(modelVar)
				.append(", ").append(test).append(")$net.result\n");
		// the decoded class vector, as a factor over the reference's levels
		cmd.append(prediction).append(" <- factor(levels(").append(reference)
				.append("$").append(referenceVar).append(")[max.col(nn_result)], levels = levels(")
				.append(reference).append("$").append(referenceVar).append("))\n");

		String png = properties.getPngFile();
		cmd.append("png(filename = '").append(png)
				.append("', width = 480, height = 480, pointsize = 12, bg = 'white')\n");
		cmd.append("plot(").append(modelVar)
				.append(", rep = 'best', main = 'neuralnet - iris')\n");

		cmd.append("cat(paste0('").append(MARKER).append("', nrow(")
				.append(prediction).append("), '|', sum(").append(prediction)
				.append(" == ").append(reference).append("$").append(referenceVar)
				.append(")))\n");
		return cmd.toString();
	}

	public long holdedMS() {
		return 3000L;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String str = sb == null ? "" : sb.toString();
		int marker = str.lastIndexOf(MARKER);
		if (marker < 0) {
			RMLogger.warn("neuralnet: no prediction to report (" + key + ")");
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
			RMLogger.warn("neuralnet: unreadable prediction (" + key + ")");
			return RComponent.SUCEESS;
		}
		try {
			int predicted = Integer.parseInt(parts[0].trim());
			int correct = Integer.parseInt(parts[1].trim());
			RMLogger.info("neuralnet predicted " + predicted + " rows, "
					+ correct + " correct");
		} catch (RuntimeException e) {
			RMLogger.warn("neuralnet: unreadable prediction (" + key + ")");
		}
		return RComponent.SUCEESS;
	}
}
