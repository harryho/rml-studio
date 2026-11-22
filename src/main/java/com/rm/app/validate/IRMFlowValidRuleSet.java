package com.rm.app.validate;

import com.rm.app.r.component.data.RDataComponent;
import com.rm.app.r.component.equation.REQComponent;
import com.rm.app.r.component.estimation.RESComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.explanation.REXComponent;
import com.rm.app.r.component.model.RModelComponent;

public interface IRMFlowValidRuleSet {

    // E1-approved 2026-11-22 (Harry): the research-flow struct gains the model
    // stage after estimation. Stages are ordering constraints, not requirements —
    // a flow presents its families in this order, skipping absent stages.
    String[] RMFLOW_STRUCT = { RDataComponent.TYPE_DATA_MODEL, REQComponent.TYPE_EQUATION,
	    RESComponent.TYPE_ESTIMATION, RModelComponent.TYPE_MODEL, REVComponent.TYPE_EVALUATION,
	    REXComponent.TYPE_EXPLANATION };

    int RM_BASIC_RULE_SERVICE = 1;

    int RM_GLS_RULE_SERVICE = 2;

    // E1-approved 2026-11-22: data admits multi-cell stages (import → split)
    // and model admits the train → predict pair, so neither is unique any more.
    String[] RMFLOW_UNIQUE_RCOMPT_TYPE = { REQComponent.TYPE_EQUATION,
	    RESComponent.TYPE_ESTIMATION, REXComponent.TYPE_EXPLANATION };

    Class[] RM_BASIC_RULES = { RMFlowBaseRuleService.class };

    String[] UNIQUE_PORT_RCMPT = { RDataComponent.TYPE_DATA_MODEL, REXComponent.TYPE_EXPLANATION };

    String[] DOUBLE_PORT_RCMPT = { REQComponent.TYPE_EQUATION, RESComponent.TYPE_ESTIMATION,
	    REVComponent.TYPE_EVALUATION };

    String[][] RMFLOW_CORR_RELATIONSHIP = {
	    { RDataComponent.TYPE_DATA_MODEL, REQComponent.TYPE_EQUATION },
	    { REQComponent.TYPE_EQUATION, RESComponent.TYPE_ESTIMATION },
	    { RESComponent.TYPE_ESTIMATION, REVComponent.TYPE_EVALUATION },
	    { REVComponent.TYPE_EVALUATION, REVComponent.TYPE_EVALUATION },
	    { REVComponent.TYPE_EVALUATION, REXComponent.TYPE_EXPLANATION },
	    { RDataComponent.TYPE_DATA_MODEL, RDataComponent.TYPE_DATA_MODEL },
	    { RDataComponent.TYPE_DATA_MODEL, RModelComponent.TYPE_MODEL },
	    { RModelComponent.TYPE_MODEL, RModelComponent.TYPE_MODEL },
	    { RModelComponent.TYPE_MODEL, REVComponent.TYPE_EVALUATION }, };

    String[][] RMFLOW_INCORR_RELATIONSHIP = {
	    { REQComponent.TYPE_EQUATION, REQComponent.TYPE_EQUATION },
	    { RESComponent.TYPE_ESTIMATION, RESComponent.TYPE_ESTIMATION },
	    { RESComponent.TYPE_ESTIMATION, REVComponent.TYPE_EVALUATION },
	    { REVComponent.TYPE_EVALUATION, REQComponent.TYPE_EQUATION },
	    { REXComponent.TYPE_EXPLANATION, REQComponent.TYPE_EQUATION },
	    { REXComponent.TYPE_EXPLANATION, RESComponent.TYPE_ESTIMATION },
	    { REQComponent.TYPE_EQUATION, REQComponent.TYPE_EQUATION },
	    { REQComponent.TYPE_EQUATION, REQComponent.TYPE_EQUATION },
	    { REQComponent.TYPE_EQUATION, REQComponent.TYPE_EQUATION }

    };

    String SPECIAL_CMPT = RESComponent.TYPE_ESTIMATION_GLS;

    String[][] RMFLOW_GLS_CORR_RELATIONSHIP = {
	    { RDataComponent.TYPE_DATA_MODEL, REQComponent.TYPE_EQUATION },
	    { REQComponent.TYPE_EQUATION, RESComponent.TYPE_ESTIMATION },
	    { RESComponent.TYPE_ESTIMATION, REVComponent.TYPE_EVALUATION },
	    { REVComponent.TYPE_EVALUATION, REVComponent.TYPE_EVALUATION },
	    { REVComponent.TYPE_EVALUATION, REXComponent.TYPE_EXPLANATION },
	    { RESComponent.TYPE_ESTIMATION, REXComponent.TYPE_EXPLANATION } };

}
