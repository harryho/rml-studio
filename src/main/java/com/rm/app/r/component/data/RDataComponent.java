package com.rm.app.r.component.data;

import java.util.List;

import com.rm.app.r.component.RComponent;

public interface RDataComponent extends RComponent{

	public static final String TYPE_DATA_MODEL = "dataModel";
	public static final String TYPE_DATA_MODEL_IMP = "dataModel.importData";
	public static final String TYPE_DATA_MODEL_SEL = "dataModel.selectData";
	public static final String TYPE_DATA_MODEL_SPLIT = "dataModel.splitData";
	public static final String TYPE_DATA_MODEL_PREPARE = "dataModel.prepare";
	public static final String TYPE_DATA_MODEL_TSBUILD = "dataModel.tsbuild";
	public static final String TYPE_DATA_MODEL_KERASSPLIT = "dataModel.kerassplit";
	public static final String TYPE_DATA_MODEL_KERASPREP = "dataModel.kerasprep";
	public static final String TYPE_DATA_MODEL_SEQRESHAPE = "dataModel.seqreshape";

	public String getDataParaName();

	public List<String> getAllNumericVariables();
	
	public boolean equals(RDataComponent com);
}
