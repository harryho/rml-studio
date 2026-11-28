package com.rm.app.r.component.model;

import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;

/**
 * The xgboost regressor with CV-selected rounds: splits the prepared frame,
 * runs the cross-validation to find the best round, trains on the training
 * part, predicts the held-out part, and draws the variable importance.
 *
 * <p>The measured values (best round, the CV RMSE, the held-out RMSE and the
 * top variable) are printed as a marker-delimited payload the callback reads
 * back, logged, and written into the display window — a regression flow has
 * no confusion table to explain, so the model states its numbers itself.
 */
public class RXGBComponent implements RModelComponent {

	public static final String TYPE_MODEL_XGB = "model.xgb";

	public static final String ATTR_XGB_PREPARED = "ATTR_XGB_PREPARED";
	public static final String ATTR_XGB_TARGET = "ATTR_XGB_TARGET";
	public static final String ATTR_XGB_FEATURES = "ATTR_XGB_FEATURES";
	public static final String ATTR_XGB_SEED = "ATTR_XGB_SEED";
	public static final String ATTR_XGB_ETA = "ATTR_XGB_ETA";
	public static final String ATTR_XGB_MAX_DEPTH = "ATTR_XGB_MAX_DEPTH";

	/** Marks the payload line inside the console echo. */
	private static final String MARKER = "RMLS|";

	private String key;

	private String prepared;

	private String target;

	private String featuresVar;

	private String seed;

	private String eta;

	private String maxDepth;

	public RXGBComponent(String key, String prepared, String target,
			String featuresVar, String seed, String eta, String maxDepth) {
		this.key = key;
		this.prepared = prepared;
		this.target = target;
		this.featuresVar = featuresVar;
		this.seed = seed;
		this.eta = eta;
		this.maxDepth = maxDepth;
	}

	public String getKey() {
		return key;
	}

	public boolean validation() throws Exception {
		if (prepared == null || "".equals(prepared = prepared.trim())) {
			prepared = "data_prepared";
		}
		if (target == null || "".equals(target = target.trim())) {
			target = "Item_Outlet_Sales";
		}
		if (featuresVar == null || "".equals(featuresVar = featuresVar.trim())) {
			featuresVar = "xgb_features";
		}
		if (seed == null || "".equals(seed = seed.trim())) {
			seed = "42";
		}
		if (eta == null || "".equals(eta = eta.trim())) {
			eta = "0.01";
		}
		if (maxDepth == null || "".equals(maxDepth = maxDepth.trim())) {
			maxDepth = "6";
		}
		return true;
	}

	/**
	 * The best round is derived from the cross-validation log with
	 * which.min — the API's early stopping does not expose it directly.
	 */
	public String getRCommand(RFlowProperties properties) {
		StringBuilder c = new StringBuilder();
		c.append("library(xgboost)\n");
		c.append("set.seed(").append(seed).append(")\n");
		c.append("set.seed(").append(seed).append("); xgb_idx <- sample(seq_len(nrow(")
				.append(prepared).append(")), size = floor(0.7 * nrow(")
				.append(prepared).append(")))\n");
		c.append("xgb_train <- ").append(prepared).append("[xgb_idx, ]; xgb_test <- ")
				.append(prepared).append("[-xgb_idx, ]\n");
		c.append("dtrain <- xgb.DMatrix(data = as.matrix(xgb_train[, ").append(featuresVar)
				.append("]), label = xgb_train[['").append(target).append("']])\n");
		c.append("params <- list(objective = 'reg:squarederror', eta = ").append(eta)
				.append(", gamma = 1, max_depth = ").append(maxDepth)
				.append(", subsample = 0.8, colsample_bytree = 0.5)\n");
		c.append("set.seed(").append(seed).append(")\n");
		c.append("cv <- xgb.cv(params = params, data = dtrain, nrounds = 1000, nfold = 5, early_stopping_rounds = 30, verbose = 0)\n");
		c.append("xgb_best_nrounds <- which.min(cv$evaluation_log$test_rmse_mean)\n");
		c.append("xgb_model <- xgb.train(params = params, data = dtrain, nrounds = xgb_best_nrounds, verbose = 0)\n");
		c.append("dtest <- xgb.DMatrix(data = as.matrix(xgb_test[, ").append(featuresVar).append("]))\n");
		c.append("xgb_pred <- predict(xgb_model, dtest)\n");
		c.append("xgb_holdout_rmse <- sqrt(mean((xgb_pred - xgb_test[['").append(target)
				.append("']])^2))\n");
		c.append("xgb_imp <- xgb.importance(model = xgb_model)\n");

		String png = properties.getPngFile();
		c.append("png(filename = '").append(png)
				.append("', width = 480, height = 480, pointsize = 12, bg = 'white')\n");
		c.append("xgb.plot.importance(xgb_imp, main = 'Big Mart - variable importance')\n");

		c.append("cat(paste0('").append(MARKER).append("', xgb_best_nrounds, '|', ")
				.append("cv$evaluation_log$test_rmse_mean[xgb_best_nrounds], '|', ")
				.append("xgb_holdout_rmse, '|', xgb_imp$Feature[1]))\n");
		return c.toString();
	}

	public long holdedMS() {
		return 5000L;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String str = sb == null ? "" : sb.toString();
		int marker = str.lastIndexOf(MARKER);
		if (marker < 0) {
			RMLogger.warn("xgboost: no measurement to report (" + key + ")");
			return RComponent.SUCEESS;
		}
		String payload = str.substring(marker + MARKER.length());
		int newline = payload.indexOf('\n');
		if (newline >= 0) {
			payload = payload.substring(0, newline);
		}
		payload = payload.trim();
		String[] parts = payload.split("\\|");
		if (parts.length < 4) {
			RMLogger.warn("xgboost: unreadable measurement (" + key + ")");
			return RComponent.SUCEESS;
		}

		StringBuilder summary = new StringBuilder();
		summary.append("Model explanation - xgb_model\n\n");
		summary.append("Target: ").append(target).append("\n");
		summary.append("Best rounds (5-fold CV): ").append(parts[0].trim()).append("\n");
		summary.append("CV RMSE: ").append(parts[1].trim()).append("\n");
		summary.append("Held-out RMSE: ").append(parts[2].trim()).append("\n");
		summary.append("Top variable: ").append(parts[3].trim()).append("\n");
		TextWindow.info.add(summary.toString());
		RMLogger.info(summary.toString());
		return RComponent.SUCEESS;
	}
}
