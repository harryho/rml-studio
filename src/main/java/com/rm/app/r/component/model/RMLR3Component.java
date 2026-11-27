package com.rm.app.r.component.model;

import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;

/**
 * The mlr3 learner chain: declare the task, train the learner, predict,
 * score, and draw the decision boundary.
 *
 * <p>The measurement is printed as a marker-delimited payload the callback
 * reads back (the console echoes the command before its output, so the
 * payload follows the LAST marker). The plot is drawn into the flow's PNG,
 * which the flow's graph window shows when it closes the device at the end
 * of the run.
 */
public class RMLR3Component implements RModelComponent {

	public static final String TYPE_MODEL_MLR3 = "model.mlr3";

	public static final String ATTR_MLR3_DATA = "ATTR_MLR3_DATA";
	public static final String ATTR_MLR3_TARGET = "ATTR_MLR3_TARGET";
	public static final String ATTR_MLR3_TASK_ID = "ATTR_MLR3_TASK_ID";
	public static final String ATTR_MLR3_LEARNER = "ATTR_MLR3_LEARNER";
	public static final String ATTR_MLR3_MEASURE = "ATTR_MLR3_MEASURE";
	public static final String ATTR_MLR3_PREDICTION = "ATTR_MLR3_PREDICTION";
	public static final String ATTR_MLR3_PLOT_X = "ATTR_MLR3_PLOT_X";
	public static final String ATTR_MLR3_PLOT_Y = "ATTR_MLR3_PLOT_Y";
	public static final String ATTR_MLR3_PLOT_RESOLUTION = "ATTR_MLR3_PLOT_RESOLUTION";

	/** Marks the payload line inside the console echo. */
	private static final String MARKER = "RMLS|";

	private String key;

	private String data;

	private String target;

	private String taskId;

	private String learner;

	private String measure;

	private String prediction;

	private String plotX;

	private String plotY;

	private String resolution;

	public RMLR3Component(String key, String data, String target,
			String taskId, String learner, String measure, String prediction,
			String plotX, String plotY, String resolution) {
		this.key = key;
		this.data = data;
		this.target = target;
		this.taskId = taskId;
		this.learner = learner;
		this.measure = measure;
		this.prediction = prediction;
		this.plotX = plotX;
		this.plotY = plotY;
		this.resolution = resolution;
	}

	public String getKey() {
		return key;
	}

	public boolean validation() throws Exception {
		if (data == null || "".equals(data = data.trim())) {
			data = "iris";
		}
		if (target == null || "".equals(target = target.trim())) {
			target = "Species";
		}
		if (taskId == null || "".equals(taskId = taskId.trim())) {
			taskId = "iris";
		}
		if (learner == null || "".equals(learner = learner.trim())) {
			learner = "classif.svm";
		}
		if (measure == null || "".equals(measure = measure.trim())) {
			measure = "classif.acc";
		}
		if (prediction == null || "".equals(prediction = prediction.trim())) {
			prediction = "mlr3_pred";
		}
		if (plotX == null || "".equals(plotX = plotX.trim())) {
			plotX = "Sepal.Length";
		}
		if (plotY == null || "".equals(plotY = plotY.trim())) {
			plotY = "Sepal.Width";
		}
		int points;
		try {
			points = Integer.parseInt(resolution.trim());
		} catch (RuntimeException e) {
			points = 0;
		}
		if (points <= 0) {
			points = 100;
		}
		resolution = String.valueOf(points);
		return true;
	}

	/**
	 * One chain: the task, the learner, the prediction, the score, the
	 * decision-boundary plot, and the measured score printed for the
	 * callback to read.
	 */
	public String getRCommand(RFlowProperties properties) {
		StringBuilder cmd = new StringBuilder();
		cmd.append("library(mlr3)\n");
		cmd.append("library(mlr3learners)\n");
		cmd.append("library(ggplot2)\n");
		cmd.append("mlr3_task <- TaskClassif$new(id = \"").append(taskId)
				.append("\", backend = ").append(data).append(", target = \"")
				.append(target).append("\")\n");
		cmd.append("mlr3_learner <- lrn(\"").append(learner).append("\")\n");
		cmd.append("mlr3_learner$train(mlr3_task)\n");
		cmd.append("mlr3_prediction <- mlr3_learner$predict(mlr3_task)\n");
		// the downstream components need a factor carrying the reference's
		// levels, not the prediction object
		cmd.append(prediction).append(" <- factor(as.character(mlr3_prediction$response), levels = levels(")
				.append(data).append("$").append(target).append("))\n");
		cmd.append("mlr3_score <- as.numeric(mlr3_prediction$score(msr(\"").append(measure)
				.append("\")))\n");

		// the decision boundary: the two plot axes over their range, the
		// other features held at their mean, so the grid carries every
		// feature the task expects
		// the task's data: task$backend is the backend object, the data
		// table is task$data()
		cmd.append("mlr3_data <- mlr3_task$data()\n");
		cmd.append("mlr3_grid <- expand.grid(").append(plotX)
				.append(" = seq(min(mlr3_data[[\"").append(plotX)
				.append("\"]]), max(mlr3_data[[\"").append(plotX)
				.append("\"]]), length.out = ").append(resolution).append("), ")
				.append(plotY).append(" = seq(min(mlr3_data[[\"")
				.append(plotY).append("\"]]), max(mlr3_data[[\"")
				.append(plotY).append("\"]]), length.out = ")
				.append(resolution).append("))\n");
		cmd.append("for (mlr3_f in setdiff(mlr3_task$feature_names, c(\"")
				.append(plotX).append("\", \"").append(plotY)
				.append("\"))) mlr3_grid[[mlr3_f]] <- mean(mlr3_data[[mlr3_f]])\n");
		cmd.append("mlr3_grid$response <- as.character(mlr3_learner$predict_newdata(mlr3_grid)$response)\n");

		String png = properties.getPngFile();
		cmd.append("png(filename = '").append(png)
				.append("', width = 480, height = 480, pointsize = 12, bg = 'white')\n");
		cmd.append("print(ggplot(mlr3_grid, aes(").append(plotX).append(", ")
				.append(plotY)
				.append(", fill = response)) + geom_tile(alpha = 0.4) + geom_point(data = ")
				.append(data).append(", aes(").append(plotX).append(", ")
				.append(plotY).append(", fill = ").append(target)
				.append("), size = 2) + labs(title = '").append(learner)
				.append(" decision boundary'))\n");

		// the score and the number of predictions, for the callback
		cmd.append("cat(paste0('").append(MARKER).append("', mlr3_score, '|', nrow(")
				.append("mlr3_prediction)))\n");
		return cmd.toString();
	}

	public long holdedMS() {
		return 3000L;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String str = sb == null ? "" : sb.toString();
		int marker = str.lastIndexOf(MARKER);
		if (marker < 0) {
			RMLogger.warn("mlr3: no score to read (" + key + ")");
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
			RMLogger.warn("mlr3: unreadable score (" + key + ")");
			return RComponent.SUCEESS;
		}
		try {
			double score = Double.parseDouble(parts[0].trim());
			int count = Integer.parseInt(parts[1].trim());
			RMLogger.info("mlr3 " + learner + " scored " + score + " on "
					+ count + " predictions");
		} catch (RuntimeException e) {
			RMLogger.warn("mlr3: unreadable score (" + key + ")");
		}
		return RComponent.SUCEESS;
	}
}
