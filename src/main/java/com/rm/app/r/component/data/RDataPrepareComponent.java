package com.rm.app.r.component.data;

import java.util.ArrayList;
import java.util.List;

import com.rm.app.exception.RMException;
import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.RMEngine;
import com.rm.app.r.flow.RFlowProperties;

/**
 * Prepares a raw frame for gradient boosting: per-group imputation of the
 * missing values, the log transform on the skewed numerics, one-hot encoding
 * of the categoricals, and the centre-and-scale transform on the features.
 *
 * <p>Emits the prepared frame and the feature-name vector the model consumes.
 */
public class RDataPrepareComponent implements RDataComponent {

	public static final String TYPE_DATA_MODEL_PREPARE = "dataModel.prepare";

	public static final String ATTR_PREPARE_INPUT = "ATTR_PREPARE_INPUT";
	public static final String ATTR_PREPARE_TARGET = "ATTR_PREPARE_TARGET";
	public static final String ATTR_PREPARE_OUTPUT = "ATTR_PREPARE_OUTPUT";
	public static final String ATTR_PREPARE_FEATURES = "ATTR_PREPARE_FEATURES";

	/** Marks the payload line inside the console echo. */
	private static final String MARKER = "RMLSPREP|";

	private String key;

	private String inputData;

	private String target;

	private String output;

	private String featuresVar;

	public RDataPrepareComponent(String key, String inputData, String target,
			String output, String featuresVar) {
		this.key = key;
		this.inputData = inputData;
		this.target = target;
		this.output = output;
		this.featuresVar = featuresVar;
	}

	public String getKey() {
		return key;
	}

	/** Called by the dispatcher when the cell's own input attribute is blank. */
	public void setFormDataInput(String inputData) {
		this.inputData = inputData;
	}

	public boolean validation() throws Exception {
		if (inputData == null || "".equals(inputData = inputData.trim())) {
			throw new RMException(key + ":  Please imput the Data Frame in Data Preparation!");
		}
		if (target == null || "".equals(target = target.trim())) {
			throw new RMException(key + ":  Please imput the Target Column in Data Preparation!");
		}
		if (output == null || "".equals(output = output.trim())) {
			output = "data_prepared";
		}
		if (featuresVar == null || "".equals(featuresVar = featuresVar.trim())) {
			featuresVar = "xgb_features";
		}
		return true;
	}

	public String getDataParaName() {
		return output;
	}

	/**
	 * The shared numeric-variable reader treats the echo containing the frame
	 * name as a failure, and this component's command mentions the frame many
	 * times — so the numeric names are read with a dedicated call after the
	 * preparation has run.
	 */
	public List<String> getAllNumericVariables() {
		List<String> list = new ArrayList<String>();
		String chain = getRCommand(null);
		String chainInfo = RMEngine.executeAndWaitReturn(chain, 300, false);
		System.out.println("[prepare-diag] chain ==BEGIN==\n" + chain
				+ "\n==END==");
		System.out.println("[prepare-diag] chain echo ==BEGIN==\n" + chainInfo
				+ "\n==END==");
		String info = RMEngine.executeAndWaitReturn(
				"paste(names(data_prepared)[sapply(data_prepared, is.numeric)], collapse=',')",
				200, false);
		System.out.println("[prepare-diag] names info ==BEGIN==\n" + info + "\n==END==");
		if (info == null) {
			return list;
		}
		int line = info.lastIndexOf("[1]");
		if (line < 0) {
			return list;
		}
		String names = info.substring(line + 3).replace('"', ' ').trim();
		for (String n : names.split(",")) {
			if (!n.trim().isEmpty()) {
				list.add(n.trim());
			}
		}
		return list;
	}

	public boolean equals(RDataComponent com) {
		return com instanceof RDataPrepareComponent
				&& key.equals(com.getKey());
	}

	/**
	 * The imputation uses per-group means/modes with an overall fallback, and
	 * the zero visibility values take the item's mean — an item whose
	 * visibility is always zero would give log(0), and -Inf breaks the
	 * booster.
	 */
	public String getRCommand(RFlowProperties properties) {
		StringBuilder c = new StringBuilder();
		c.append("library(caret)\n");
		c.append("data_prepared_src <- ").append(inputData).append("\n");
		c.append("na_w <- is.na(data_prepared_src$Item_Weight)\n");
		c.append("if (any(na_w)) { item_mean <- tapply(data_prepared_src$Item_Weight[!na_w], data_prepared_src$Item_Identifier[!na_w], mean); repl <- unlist(item_mean[as.character(data_prepared_src$Item_Identifier[na_w])]); repl[is.na(repl)] <- mean(data_prepared_src$Item_Weight, na.rm = TRUE); data_prepared_src$Item_Weight[na_w] <- repl }\n");
		c.append("na_s <- is.na(data_prepared_src$Outlet_Size)\n");
		c.append("if (any(na_s)) { type_mode <- tapply(as.character(data_prepared_src$Outlet_Size[!na_s]), data_prepared_src$Outlet_Type[!na_s], function(x) as.character(mode(x))); repl <- unlist(type_mode[as.character(data_prepared_src$Outlet_Type[na_s])]); repl[is.na(repl)] <- 'Medium'; data_prepared_src$Outlet_Size[na_s] <- repl }\n");
		c.append("vis <- data_prepared_src$Item_Visibility; zero <- vis == 0\n");
		c.append("if (any(zero)) { item_mean <- tapply(vis[!zero], data_prepared_src$Item_Identifier[!zero], mean); repl <- unlist(item_mean[as.character(data_prepared_src$Item_Identifier[zero])]); repl[is.na(repl)] <- mean(vis[!zero]); vis[zero] <- repl }\n");
		c.append("data_prepared_src$Item_Visibility <- vis\n");
		c.append("for (col in c('Item_Weight', 'Item_Visibility', 'Item_MRP')) data_prepared_src[[col]] <- log(data_prepared_src[[col]])\n");
		c.append("dummies <- caret::dummyVars(~ . - Item_Identifier - Outlet_Identifier, data_prepared_src)\n");
		c.append(output).append(" <- as.data.frame(predict(dummies, newdata = data_prepared_src))\n");
		c.append(featuresVar).append(" <- setdiff(names(").append(output)
				.append("), c('").append(target).append("'))\n");
		c.append("pp <- caret::preProcess(").append(output).append("[, ")
				.append(featuresVar).append("], method = c('center', 'scale'))\n");
		c.append(output).append("[, ").append(featuresVar).append("] <- predict(pp, newdata = ")
				.append(output).append("[, ").append(featuresVar).append("])\n");
		c.append("cat(paste0('").append(MARKER).append("', nrow(").append(output)
				.append("), '|', length(").append(featuresVar).append(")))\n");
		return c.toString();
	}

	public long holdedMS() {
		return 3000L;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String str = sb == null ? "" : sb.toString();
		int marker = str.lastIndexOf(MARKER);
		if (marker < 0) {
			RMLogger.warn("prepare: no payload (" + key + ")");
			return RComponent.SUCEESS;
		}
		String payload = str.substring(marker + MARKER.length());
		int newline = payload.indexOf('\n');
		if (newline >= 0) {
			payload = payload.substring(0, newline);
		}
		String[] parts = payload.trim().split("\\|");
		if (parts.length >= 2) {
			RMLogger.info("prepared " + parts[0].trim() + " rows with "
					+ parts[1].trim() + " features");
		}
		return RComponent.SUCEESS;
	}
}
