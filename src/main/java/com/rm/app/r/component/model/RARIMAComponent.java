package com.rm.app.r.component.model;

import com.rm.app.log.RMLogger;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;

/**
 * The ARIMA model on a price series: the chronological 80/20 split (row
 * order preserved — a time series is never shuffled), the auto-selected
 * ARIMA order on the training part, the 7-day forecast, the accuracy table
 * against the held-out part, the forecast plot, and the stated outcome.
 *
 * <p>The chronological cut is folded into the model: the split of a
 * one-dimensional series has no consumer other than this component, so a
 * separate split cell would add wiring without value (recorded in the
 * tranche note).
 */
public class RARIMAComponent implements RModelComponent {

	public static final String TYPE_MODEL_ARIMA = "model.arima";

	public static final String ATTR_ARIMA_SERIES = "ATTR_ARIMA_SERIES";
	public static final String ATTR_ARIMA_RATIO = "ATTR_ARIMA_RATIO";
	public static final String ATTR_ARIMA_HORIZON = "ATTR_ARIMA_HORIZON";

	/** Marks the payload line inside the console echo. */
	private static final String MARKER = "RMLS|";

	private String key;

	private String series;

	private String ratio;

	private String horizon;

	public RARIMAComponent(String key, String series, String ratio,
			String horizon) {
		this.key = key;
		this.series = series;
		this.ratio = ratio;
		this.horizon = horizon;
	}

	public String getKey() {
		return key;
	}

	public boolean validation() throws Exception {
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

	public String getRCommand(RFlowProperties properties) {
		StringBuilder c = new StringBuilder();
		c.append("library(forecast)\n");
		// chronological split: row order preserved, never shuffled
		c.append("fcast_cut <- floor(").append(ratio).append(" * length(")
				.append(series).append("))\n");
		c.append("fcast_train <- ").append(series).append("[1:fcast_cut]; fcast_test <- ")
				.append(series).append("[(fcast_cut + 1):length(").append(series)
				.append(")]\n");
		c.append("nflx_fit <- auto.arima(fcast_train, seasonal = TRUE, stepwise = TRUE, biasadj = TRUE)\n");
		c.append("nflx_order <- paste(as.numeric(arimaorder(nflx_fit)), collapse = ',')\n");
		c.append("nflx_fc <- forecast(nflx_fit, h = ").append(horizon).append(")\n");
		c.append("fcast_acc <- accuracy(nflx_fc, coredata(fcast_test)[1:").append(horizon).append("])\n");

		String png = properties.getPngFile();
		c.append("png(filename = '").append(png)
				.append("', width = 480, height = 480, pointsize = 12, bg = 'white')\n");
		c.append("plot(nflx_fc, main = 'NFLX close - ").append(horizon)
				.append("-day forecast', xlab = 'Date', ylab = 'USD')\n");

		c.append("cat(paste0('").append(MARKER).append("', nflx_order, '|', ")
				.append("length(nflx_fc$mean), '|', ")
				.append("sprintf('%.10f', fcast_acc[2, 'ME']), '|', ")
				.append("sprintf('%.10f', fcast_acc[2, 'RMSE']), '|', ")
				.append("sprintf('%.10f', fcast_acc[2, 'MAE']), '|', ")
				.append("sprintf('%.10f', fcast_acc[2, 'MAPE']), '|', ")
				.append("fcast_cut, '|', length(fcast_test)))\n");
		return c.toString();
	}

	public long holdedMS() {
		return 5000L;
	}

	/** Reads one accuracy value out of the payload: 2 = ME, 3 = RMSE, 4 = MAE, 5 = MAPE. */
	public static String payloadValue(String echo, int index) {
		if (echo == null) {
			return null;
		}
		int marker = echo.lastIndexOf(MARKER);
		if (marker < 0) {
			return null;
		}
		String payload = echo.substring(marker + MARKER.length());
		int newline = payload.indexOf('\n');
		if (newline >= 0) {
			payload = payload.substring(0, newline);
		}
		String[] parts = payload.trim().split("\\|");
		if (parts.length < index + 1) {
			return null;
		}
		return parts[index].trim();
	}

	public int handleCallBack(StringBuffer sb, RFlowProperties properties) {
		String str = sb == null ? "" : sb.toString();
		String order = payloadValue(str, 0);
		if (order == null) {
			RMLogger.warn("arima: no measurement to report (" + key + ")");
			return RComponent.SUCEESS;
		}
		String me = payloadValue(str, 2);
		String rmse = payloadValue(str, 3);
		String mae = payloadValue(str, 4);
		String mape = payloadValue(str, 5);
		String cut = payloadValue(str, 6);
		String testPoints = payloadValue(str, 7);

		StringBuilder summary = new StringBuilder();
		summary.append("Model explanation - auto.arima\n\n");
		summary.append("Order (p, d, q): ").append(order).append("\n");
		summary.append("Chronological split: ").append(cut).append(" train / ")
				.append(testPoints).append(" held out\n\n");
		summary.append("Test-set accuracy over the ").append(horizon)
				.append("-day forecast:\n");
		summary.append("  ME:   ").append(me).append("\n");
		summary.append("  RMSE: ").append(rmse).append("\n");
		summary.append("  MAE:  ").append(mae).append("\n");
		summary.append("  MAPE: ").append(mape).append("%\n");
		TextWindow.info.add(summary.toString());
		RMLogger.info(summary.toString());
		return RComponent.SUCEESS;
	}
}
