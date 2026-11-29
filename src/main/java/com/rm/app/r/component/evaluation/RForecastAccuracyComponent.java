package com.rm.app.r.component.evaluation;

import javax.swing.JOptionPane;

import com.rm.app.exception.RMException;
import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.component.model.RARIMAComponent;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.util.LogicUtil;

/**
 * The held-out RMSE of the ARIMA forecast, as a thresholdable evaluation row.
 */
public class RForecastAccuracyComponent implements REVComponent {

	public static final String TYPE_EVALUATION_FCAST_ACC = "evaluation.fcastacc";

	public static final String ATTR_FCAST_SERIES = "ATTR_FCAST_SERIES";
	public static final String ATTR_FCAST_RATIO = "ATTR_FCAST_RATIO";
	public static final String ATTR_FCAST_HORIZON = "ATTR_FCAST_HORIZON";

	private String key;

	private String series;

	private String ratio;

	private String horizon;

	private String rmseExpress;

	public RForecastAccuracyComponent(String key, String series, String ratio,
			String horizon, String rmseExpress) {
		this.key = key;
		this.series = series;
		this.ratio = ratio;
		this.horizon = horizon;
		this.rmseExpress = rmseExpress;
	}

	public String getKey() {
		return key;
	}

	public boolean validation() throws Exception {
		if (rmseExpress == null || "".equals(rmseExpress = rmseExpress.trim())
				|| !LogicUtil.validExpression(rmseExpress)) {
			throw new RMException("Logic Function of " + key + " is incorrect!");
		}
		if (series == null || "".equals(series = series.trim())) {
			series = "nflx_close";
		}
		if (ratio == null || "".equals(ratio = ratio.trim())) {
			ratio = "0.8";
		}
		if (horizon == null || "".equals(horizon = horizon.trim())) {
			horizon = "7";
		}
		return true;
	}

	/**
	 * Re-measures the held-out RMSE of the model's own forecast (the
	 * forecast variable belongs to the ARIMA component, whose series, split
	 * ratio and horizon this row mirrors).
	 */
	public String getRCommand(RFlowProperties properties) {
		StringBuilder c = new StringBuilder();
		c.append("fcast_cut2 <- floor(").append(ratio).append(" * length(")
				.append(series).append("))\n");
		c.append("fcast_rmse <- sqrt(mean((as.numeric(nflx_fc$mean) - coredata(")
				.append(series).append(")[(fcast_cut2 + 1):(").append("fcast_cut2 + ")
				.append(horizon).append(")])^2))\n");
		c.append("cat(paste0('RMLSF|', fcast_rmse))\n");
		return c.toString();
	}

	public long holdedMS() {
		return 3000L;
	}

	// the console answers "[1] <rmse>"
	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String cmd = getRCommand(properties);
		RMLogger.info(cmd);

		boolean ret = false;
		String str = sb.toString().trim();
		// the command prints the RMSE as a marker payload; read it after the
		// LAST marker (the echo contains the command, which carries the marker)
		String marker = "RMLSF|";
		int index = str.lastIndexOf(marker);
		if (index != -1) {
			String val = str.substring(index + marker.length()).trim();
			int newline = val.indexOf('\n');
			if (newline >= 0) {
				val = val.substring(0, newline);
			}
			ret = LogicUtil.checkLogicByExpression(val, rmseExpress);
			if (ret) {
				RMLogger.info("Forecast RMSE: " + val + " " + rmseExpress + "  is " + ret + "!");
			} else {
				RMLogger.warn("Forecast RMSE: " + val + " " + rmseExpress + "  is " + ret + "!");
				JOptionPane.showMessageDialog(null,
						"Forecast RMSE does not pass, please modify your model specification for step Model.");
			}
		} else {
			RMLogger.info(str);
		}
		return ret ? RComponent.SUCEESS : RComponent.ERROR;
	}
}
