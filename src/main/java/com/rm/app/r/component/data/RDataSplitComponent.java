package com.rm.app.r.component.data;

import java.util.List;

import com.rm.app.exception.RMException;
import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;

public class RDataSplitComponent implements RDataComponent {

	public static final String ATTR_SPLIT_INPUT = "ATTR_SPLIT_INPUT";
	public static final String ATTR_SPLIT_RATIO = "ATTR_SPLIT_RATIO";
	public static final String ATTR_SPLIT_SEED = "ATTR_SPLIT_SEED";
	public static final String ATTR_SPLIT_TRAIN_NAME = "ATTR_SPLIT_TRAIN_NAME";
	public static final String ATTR_SPLIT_TEST_NAME = "ATTR_SPLIT_TEST_NAME";

	private String key;

	/** the upstream R data frame this component splits (e.g. the imported iris frame) */
	private String sourceData;

	private String ratio;

	private String seed;

	private String trainName;

	private String testName;

	public RDataSplitComponent(String key, String sourceData, String ratio, String seed,
			String trainName, String testName) {
		this.key = key;
		this.sourceData = sourceData;
		this.ratio = ratio;
		this.seed = seed;
		this.trainName = trainName;
		this.testName = testName;
	}

	public String getKey() {
		return key;
	}

	/** the modeling frame this component hands downstream */
	public String getDataParaName() {
		return trainName == null || "".equals(trainName.trim()) ? "train" : trainName.trim();
	}

	public List<String> getAllNumericVariables() {
		return RDataHelper.getAllNumericVarsFromR(getDataParaName(), getRCommand(null));
	}

	public void setSourceData(String sourceData) {
		this.sourceData = sourceData;
	}

	public boolean validation() throws Exception {
		if (sourceData == null || "".equals(sourceData = sourceData.trim())) {
			throw new RMException(key + ":  Please imput the Source Data in Data Splitting!");
		}
		if (ratio == null || "".equals(ratio = ratio.trim())) {
			ratio = "0.7";
		}
		if (seed == null || "".equals(seed = seed.trim())) {
			seed = "42";
		}
		return true;
	}

	// set.seed(42); idx <- sample(...); train <- src[idx, ]; test <- src[-idx, ]
	public String getRCommand(RFlowProperties properties) {
		StringBuffer cmd = new StringBuffer();
		cmd.append("set.seed(").append(seed).append(")\n");
		cmd.append("idx <- sample(seq_len(nrow(").append(sourceData)
				.append(")), size = floor(").append(ratio)
				.append(" * nrow(").append(sourceData).append(")))\n");
		cmd.append(getDataParaName()).append(" <- ").append(sourceData).append("[idx, ]\n");
		cmd.append(testName == null || "".equals(testName.trim()) ? "test" : testName.trim())
				.append(" <- ").append(sourceData).append("[-idx, ]");
		return cmd.toString();
	}

	public long holdedMS() {
		return 500L;
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String cmd = getRCommand(properties);
		RMLogger.info(cmd);

		String str = sb.toString();
		if (str != null && (str.indexOf("Error") >= 0 || str.indexOf("Warning message") >= 0)) {
			RMLogger.warn(str);
			return RComponent.ERROR;
		}
		RMLogger.info("train/test frames created from " + sourceData + " (ratio " + ratio + ", seed " + seed + ")");
		return RComponent.SUCEESS;
	}

	public boolean equals(RDataComponent com) {
		return com instanceof RDataSplitComponent
				&& key.equals(com.getKey());
	}
}
