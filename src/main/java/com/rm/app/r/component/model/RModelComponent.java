package com.rm.app.r.component.model;

import com.rm.app.r.component.RComponent;

public interface RModelComponent extends RComponent {

	public static final String TYPE_MODEL = "model";
	public static final String TYPE_MODEL_NN = "model.nn";
	public static final String TYPE_MODEL_PREDICT = "model.predict";
	public static final String TYPE_MODEL_MLR3 = "model.mlr3";
	public static final String TYPE_MODEL_NEURALNET = "model.neuralnet";
	public static final String TYPE_MODEL_XGB = "model.xgb";
	public static final String TYPE_MODEL_ARIMA = "model.arima";
	public static final String TYPE_MODEL_KERAS = "model.keras";
	public static final String TYPE_MODEL_KERASLSTM = "model.keraslstm";

	/** The R variable the fitted model is bound to (e.g. nn_model). */
	public static final String ATTR_MODEL_VAR = "ATTR_MODEL_VAR";
}
