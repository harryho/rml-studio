package com.rm.app.r;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.swing.SwingUtilities;

import com.rm.app.RMAppConst;
import com.rm.app.RMAppContext;
import com.rm.app.exception.RMException;
import com.rm.app.graph.Attribute;
import com.rm.app.graph.RMGraph;
import com.rm.app.graph.RMCellViewFactory;
import com.rm.app.graph.RMGraphCell;
import com.rm.app.graph.RMModel;
import com.rm.app.log.RMLogger;
import com.rm.app.log.SystemLogger;
import com.rm.app.validate.RMFlowValidator;
import com.rm.app.r.component.data.RDataComponent;
import com.rm.app.r.component.data.RDataPrepareComponent;
import com.rm.app.r.component.data.RKerasSplitComponent;
import com.rm.app.r.component.data.RTSBuildComponent;
import com.rm.app.r.component.data.RDataHelper;
import com.rm.app.r.component.data.RDataImportComponent;
import com.rm.app.r.component.data.RDataSplitComponent;
import com.rm.app.r.component.equation.RDefaultEQComponent;
import com.rm.app.r.component.equation.REQComponent;
import com.rm.app.r.component.equation.RSEMComponent;
import com.rm.app.r.component.estimation.RESComponent;
import com.rm.app.r.component.estimation.RGLSComponent;
import com.rm.app.r.component.estimation.RMLEComponent;
import com.rm.app.r.component.estimation.RMRComponent;
import com.rm.app.r.component.model.RMLR3Component;
import com.rm.app.r.component.model.RXGBComponent;
import com.rm.app.r.component.model.RARIMAComponent;
import com.rm.app.r.component.model.RKerasModelComponent;
import com.rm.app.r.component.model.RKerasLSTMComponent;
import com.rm.app.r.component.model.RNeuralnetComponent;
import com.rm.app.r.component.model.RModelComponent;
import com.rm.app.r.component.model.RNNComponent;
import com.rm.app.r.component.model.RPredictComponent;
import com.rm.app.r.component.evaluation.RAutoCorrectComponent;
import com.rm.app.r.component.evaluation.RAccuracyComponent;
import com.rm.app.r.component.evaluation.RXGBRMSEComponent;
import com.rm.app.r.component.evaluation.RForecastAccuracyComponent;
import com.rm.app.r.component.evaluation.RKerasEvaluateComponent;
import com.rm.app.r.component.evaluation.RKerasConfusionComponent;
import com.rm.app.r.component.evaluation.RConfusionComponent;
import com.rm.app.r.component.evaluation.RCookComponent;
import com.rm.app.r.component.evaluation.RDffitsComponent;
import com.rm.app.r.component.evaluation.REVComponent;
import com.rm.app.r.component.evaluation.RHATComponent;
import com.rm.app.r.component.evaluation.RNFIComponent;
import com.rm.app.r.component.evaluation.RNcvComponent;
import com.rm.app.r.component.evaluation.RNormalityComponent;
import com.rm.app.r.component.evaluation.RPValueComponent;
import com.rm.app.r.component.evaluation.RRSquareComponent;
import com.rm.app.r.component.evaluation.RRmseaComponent;
import com.rm.app.r.component.evaluation.RRstudentComponent;
import com.rm.app.r.component.evaluation.RVIFComponent;
import com.rm.app.r.component.explanation.RComExComponent;
import com.rm.app.r.component.explanation.RModelExComponent;
import com.rm.app.r.component.explanation.RCusExComponent;
import com.rm.app.r.component.explanation.REXComponent;
import com.rm.app.r.component.explanation.RSTDExComponent;
import com.rm.app.r.flow.RFlow;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.GraphWindow;
import com.rm.app.r.flow.output.TextWindow;

public class RHelper {

    public static GraphWindow CURRENT_OUTPUT_GRAGH_WINDOW = null;
    public static TextWindow CURRENT_OUTPUT_TEXT_WINDOW = null;

    private static RMWorker CURRENT_WORKER = null;

    public static RFlow CURRENT_FLOW = null;

    public static boolean isRunning = false;

    /** Every session of this application run, oldest first. */
    private static final List<RunSession> SESSIONS = new CopyOnWriteArrayList<RunSession>();

    public static List<RunSession> sessions() {
	return SESSIONS;
    }

    /** The one running session, or null. Many finished sessions may coexist. */
    public static RunSession activeSession() {
	for (RunSession s : SESSIONS) {
	    if (s.isRunning())
		return s;
	}
	return null;
    }

    public static boolean isRunActive() {
	return activeSession() != null;
    }

    public static void recordQueued(String flowName, String flowPath) {
	SESSIONS.add(new RunSession(flowName, flowPath, null, false, null, RunSession.State.QUEUED));
    }

    public static void removeSession(RunSession session) {
	if (session == null || !session.isFinished())
	    return;
	if (session.textWindow != null)
	    session.textWindow.dispose();
	if (session.graphWindow != null)
	    session.graphWindow.dispose();
	SESSIONS.remove(session);
    }

    /**
     * Put a session's canvas back: the snapshot re-attaches through the one
     * swap helper (which re-binds the model listeners), then the file
     * identity the session captured at ▶ is restored. The snapshot shows what
     * ran, not what the file says now.
     */
    public static void showSession(RunSession session) {
	if (session == null || session.snapshot == null)
	    return;
	attachCanvasCache(session.snapshot);
	RMGraph graph = RMAppContext.getGraph();
	graph.setReferXML(session.snapshotReferXML);
	graph.setIsSaved(session.snapshotSaved);
    }

    /** Bring a session's own output windows forward. */
    public static void showSessionOutput(RunSession session) {
	if (session == null)
	    return;
	if (session.textWindow != null)
	    session.textWindow.setVisible(true);
	if (session.graphWindow != null)
	    session.graphWindow.setVisible(true);
    }

    /**
     * The one canvas swap: install the new layout cache, then re-bind every
     * model-bound listener if the swap replaced the model. Without the
     * re-bind, undo, the status bar and the pane's scale listeners stay
     * registered on the replaced model and go deaf.
     */
    public static void attachCanvasCache(org.jgraph.graph.GraphLayoutCache newCache) {
	RMGraph graph = RMAppContext.getGraph();
	org.jgraph.graph.GraphLayoutCache oldCache = graph.getGraphLayoutCache();
	org.jgraph.graph.GraphModel oldModel = graph.getModel();
	graph.setGraphLayoutCache(newCache);
	org.jgraph.graph.GraphModel newModel = graph.getModel();
	if (newModel == oldModel)
	    return;
	Object pane = RMAppContext.get(RMAppConst.RM_RESEARCH_FLOW_PANE);
	if (pane instanceof com.rm.app.ui.RMAppDiagramPane)
	    ((com.rm.app.ui.RMAppDiagramPane) pane).swapModelBindings(oldCache, newCache);
	com.rm.app.util.RMAppFocusManager.currentGraphFocusManager
		.swapModelBindings(oldCache, newCache);
    }

    private static String flowNameOf(RMGraph graph) {
	String path = graph.getReferXML();
	if (path == null || path.trim().isEmpty())
	    return "untitled";
	String name = path.replace('\\', '/');
	int slash = name.lastIndexOf('/');
	name = name.substring(slash + 1);
	if (name.toLowerCase().endsWith(".rmls"))
	    name = name.substring(0, name.length() - 5);
	return name;
    }

    /**
     * Hide (never dispose) the output windows that belong to the active
     * session — a canvas swap must leave the session's results reachable.
     * Windows with no session behind them keep the era dispose behaviour.
     */
    public static void hideCurrentOutputWindow() {
	RunSession session = activeSession();
	if (session != null) {
	    if (CURRENT_OUTPUT_GRAGH_WINDOW != null)
		CURRENT_OUTPUT_GRAGH_WINDOW.setVisible(false);
	    if (CURRENT_OUTPUT_TEXT_WINDOW != null)
		CURRENT_OUTPUT_TEXT_WINDOW.setVisible(false);
	    return;
	}
	cleanCurrentOutputWindow();
    }

    public static boolean stopReasearchFlow() {
	RMLogger.debug("==========> i want to stop! "
		+ (CURRENT_FLOW == null ? "null" : String.valueOf(CURRENT_FLOW.hasStopCommand)));
	RMLogger.debug("==========> i want to stop CURRENT_WORKER =  " + CURRENT_WORKER);
	RMLogger.debug("==========> i want to stop CURRENT_FLOW =  " + CURRENT_FLOW);
	RunSession session = activeSession();
	if (CURRENT_WORKER != null && CURRENT_FLOW != null && session != null && session.isRunning()) {
	    session.stopRequested = true;
	    CURRENT_FLOW.hasStopCommand = true;
	    CURRENT_WORKER.interrupt();
	    // isRunning stays true until the worker's finish hook runs — the
	    // run has not left the R engine yet, and a second run must not
	    // start while it holds it
	}
	return true;
    }

    public static boolean runResearchFlow(List flows) throws Exception {

	RMGraph runGraph = RMAppContext.getGraph();
	RunSession session = new RunSession(flowNameOf(runGraph), runGraph.getReferXML(),
		runGraph.getGraphLayoutCache(), runGraph.isSaved(), runGraph.getReferXML());
	return runSession(session, flows);
    }

    /**
     * Starts one session's worker. The shared run path for ▶ (the visible
     * canvas) and for a queued start (a scratch canvas loaded from the
     * flow's file — the visible canvas keeps showing what the user opened).
     */
    private static boolean runSession(final RunSession session, List flows) throws Exception {

	setRunningStatus();
	SESSIONS.add(session);

	boolean result = false;
	if (flows == null || flows.size() == 0) {
	    session.finish(false);
	    session.outcome = "nothing to run";
	    cleanRunningStatus();
	    return result;
	}
	RMLogger.debug("flows:" + flows);
	List<RFlow> rfolws = getRResearchFlow(flows);
	RMLogger.info("Validation is ok.");
	final List<RFlow> flowList = rfolws;
	CURRENT_WORKER = new RMWorker(flowList) {

	    boolean result = false;

	    public Object construct() {
		boolean headless = java.awt.GraphicsEnvironment.isHeadless();
		TextWindow tw = headless ? null : new TextWindow(session.flowName);
		session.textWindow = tw;
		RMLogger.warn("Research flow is running ... ");
		for (int i = 0, k = flowList.size(); i < k; i++) {
		    CURRENT_FLOW = flowList.get(i);
		    session.flow = CURRENT_FLOW;
		    session.progressText = session.flowName + " (" + (i + 1) + "/" + k + ")";
		    updateRunningChip();
		    try {
			result = CURRENT_FLOW.run();
			if (result) {
			    break;
			} else {
			    if (i != k - 1) {// not the last branch
			    }
			}
		    } catch (Exception e) {
			e.printStackTrace();
		    }
		}
		if (result) {
		    RMLogger.warn("Research flow launch successfully!");
		    // the display windows are Swing state: created and shown on
		    // the EDT — off-EDT window showing wedged the screen mid-run
		    final TextWindow textWindow = tw;
		    final boolean success = result;
		    SwingUtilities.invokeLater(new Runnable() {
			public void run() {
			    if (textWindow != null && success) {
				textWindow.display();
				CURRENT_OUTPUT_TEXT_WINDOW = textWindow;
			    }
			}
		    });
		} else {
		    RMLogger.warn("Research flow launch unsuccessfully!");
		}

		RMLogger.warn("END");
		session.finish(result);
		cleanRunningStatus();
		scheduleNextQueued();
		return result;
	    }

	};

	CURRENT_WORKER.start();
	return result;
    }

    /**
     * When the running session ends, the oldest queued flow starts
     * automatically - off-screen: the file loads onto a scratch canvas, the
     * visible canvas keeps showing what the user is working on, and the
     * queued run's snapshot is re-pickable from the runs list.
     */
    private static void scheduleNextQueued() {
	RunSession pick = null;
	for (RunSession s : SESSIONS) {
	    if (s.state == RunSession.State.QUEUED && s.flowPath != null) {
		pick = s;
		break;
	    }
	}
	if (pick == null) {
	    return;
	}
	final RunSession queued = pick;
	Thread starter = new Thread(new Runnable() {
	    public void run() {
		try {
		    Thread.sleep(600);
		} catch (InterruptedException e) {
		    return;
		}
		startQueued(queued);
	    }
	}, "queued-pick");
	starter.setDaemon(true);
	starter.start();
    }

    /** Starts a queued session from its file, on a scratch canvas. */
    public static void startQueued(final RunSession queued) {
	Thread starter = new Thread(new Runnable() {
	    public void run() {
		synchronized (RHelper.class) {
		    if (isRunActive()) {
			return; // a run sneaked in between the pick and the start
		    }
		    try {
			Object decoded = com.rm.app.io.RMXMLLoader.readFile(queued.flowPath);
			if (decoded == null) {
			    queued.finish(false);
			    queued.outcome = "file unreadable";
			    RMLogger.warn("Queued \"" + queued.flowName
				    + "\" failed - its file did not decode.");
			    return;
			}
			RMGraph scratch = new RMGraph(new RMModel());
			scratch.getGraphLayoutCache()
				.setFactory(new RMCellViewFactory());
			com.rm.app.io.RMXMLLoader.insertDecoded(
				(org.jgraph.graph.GraphLayoutCache) decoded, scratch);
			if (!com.rm.app.validate.RMFlowValidator
				.isValidResearchFlow(scratch)) {
			    queued.finish(false);
			    queued.outcome = "invalid flow";
			    RMLogger.warn("Queued \"" + queued.flowName
				    + "\" failed validation and was skipped: "
				    + com.rm.app.validate.RMFlowValidationMessage
					    .getErrorMessage());
			    return;
			}
			queued.fillSnapshot(scratch.getGraphLayoutCache(), true,
				queued.flowPath);
			queued.state = RunSession.State.RUNNING;
			RMLogger.info("Queued \"" + queued.flowName
					+ "\" starts now (off-screen).");
			runSession(queued, RMAppContext.activeRMFlows);
		    } catch (Exception e) {
			queued.finish(false);
			queued.outcome = "start failed";
			SystemLogger.fileLogger
				.error("queued start failed: " + queued.flowName, e);
		    }
		}
	    }
	}, "queued-starter");
	starter.setDaemon(true);
	starter.start();
    }

    private static void updateRunningChip() {
	RunSession session = activeSession();
	final String text = session == null ? "RML Studio"
	    : "Running: " + (session.progressText.isEmpty() ? session.flowName : session.progressText);
	SwingUtilities.invokeLater(new Runnable() {
	    public void run() {
		com.rm.app.ui.RMAppStatusBar.setLeftStatus(text);
	    }
	});
    }

    public static void cleanRunningStatus() {
	isRunning = false;
	updateRunningChip();
	if (RMAppContext.stopButton != null)
	    RMAppContext.stopButton.setBackground(new Color(204, 100, 100));
	if (RMAppContext.runButton != null)
	    RMAppContext.runButton.setBackground(new Color(255, 255, 255));
    }

    public static void setRunningStatus() {
	isRunning = true;
	updateRunningChip();
	if (RMAppContext.runButton != null)
	    RMAppContext.runButton.setBackground(new Color(204, 100, 100));
	if (RMAppContext.stopButton != null)
	    RMAppContext.stopButton.setBackground(new Color(255, 255, 255));
    }

    private static List<RFlow> getRResearchFlow(List flows) throws Exception {

	List<RFlow> runnableFlows = new ArrayList<RFlow>(flows.size());

	for (int i = 0; i < 1; i++) {
	    RFlow flow = new RFlow(i);
	    List subList = (List) flows.get(i);

	    RFlowProperties properties = new RFlowProperties();

	    for (int k = 0; k < subList.size(); k++) {
		RMGraphCell cell = (RMGraphCell) subList.get(k);
		String cellType = cell.getClassifierKey();
//		 System.out.println( cellType + "    "+ cell.getKey());
		if (RDataComponent.TYPE_DATA_MODEL.equals(cellType)) {

		    List<String> def_depend_var = new ArrayList<String>();
		    List<String> def_independ_var = new ArrayList<String>();

		    RDataComponent dataCom = RDataHelper.buildDataComponent(cell);
		    if (dataCom instanceof RKerasSplitComponent) {
			RKerasSplitComponent ks = (RKerasSplitComponent) dataCom;
			String explicitInput = cell.getParaStringValue(RKerasSplitComponent.ATTR_KS_INPUT);
			if (explicitInput == null || "".equals(explicitInput.trim())) {
			    ks.setFormDataInput(properties.getDataParaName());
			}
		    }
		    if (dataCom instanceof RTSBuildComponent) {
			RTSBuildComponent tsb = (RTSBuildComponent) dataCom;
			String explicitInput = cell.getParaStringValue(RTSBuildComponent.ATTR_TSBUILD_INPUT);
			if (explicitInput == null || "".equals(explicitInput.trim())) {
			    tsb.setFormDataInput(properties.getDataParaName());
			}
		    }
		    if (dataCom instanceof RDataPrepareComponent) {
			RDataPrepareComponent prepare = (RDataPrepareComponent) dataCom;
			String explicitInput = cell.getParaStringValue(RDataPrepareComponent.ATTR_PREPARE_INPUT);
			if (explicitInput == null || "".equals(explicitInput.trim())) {
			    prepare.setFormDataInput(properties.getDataParaName());
			}
		    }
		    if (dataCom instanceof RDataSplitComponent) {
			// the split consumes the upstream frame name — the cell's explicit input
			// wins, else the name carried by the flow properties (the import chain)
			RDataSplitComponent split = (RDataSplitComponent) dataCom;
			String explicitInput = cell.getParaStringValue(RDataSplitComponent.ATTR_SPLIT_INPUT);
			if (explicitInput == null || "".equals(explicitInput.trim())) {
			    split.setSourceData(properties.getDataParaName());
			}
		    }
		    dataCom.validation();

		    dataCom = RDataHelper.getDefaultVariables(dataCom, def_independ_var, def_depend_var);

		    RMLogger.debug("getDataParaName=============> " + dataCom.getDataParaName());

		    properties.setDataParaName(dataCom.getDataParaName());
		    properties.setDef_independ_var(def_independ_var);
		    properties.setDef_depend_var(def_depend_var);

		    if (dataCom instanceof RDataImportComponent) {
			RDataImportComponent a = (RDataImportComponent) dataCom;
			properties.setNumOfObs(a.getNumOfObs());
			properties.setSemPickVarList(a.getPickVarList());
			properties.setSemInitialVarList(a.getInitialVarList());
			properties.setSemMatrix(a.getMatrix());
		    }

		    flow.addItem(dataCom);

		} else if (REQComponent.TYPE_EQUATION.equals(cellType)) {

		    // eq not need to add to the executed flow
		    RDefaultEQComponent eqitem = new RDefaultEQComponent(cell.getKey());

		    properties.setEqType(eqitem.getKey());

		    if (REQComponent.TYPE_EQUATION_MR.equals(eqitem.getKey())) {

			// check whether the data file just include 1
			// independent variables
			if (properties.getDef_independ_var() != null && properties.getDef_independ_var().size() == 1) {
			    throw new RMException(cell.getUserObject()
				    + ":  Only Simple Regression can be selected for this data file!");
			}

			// get independent variable & dependent variable
			Attribute dependentVar = (Attribute) cell.getDataMap().get("DEPENDENT");

			String dependentVarValue = null;
			if (dependentVar != null) {
			    List<String> dependentList = (List<String>) dependentVar.getValue();
			    if (dependentList.size() > 0) {
				dependentVarValue = dependentList.get(0);
			    }
			}

			Attribute independentVar = (Attribute) cell.getDataMap().get("INDEPENDENT");

			List independentVarList = null;

			if (independentVar != null) {
			    independentVarList = (List) independentVar.getValue();
			}
			RMLogger.debug("independentVarList---->  " + independentVarList);

			if (dependentVarValue == null || "".equals(dependentVarValue = dependentVarValue.trim())) {
			    // get the first var from data file by default
			    if (properties.getDef_depend_var() == null || properties.getDef_depend_var().size() == 0) {
				throw new RMException(cell.getUserObject()
					+ ":  Please imput the Dependent Variable in MR Model!");
			    }

			    properties.setDepend_var(properties.getDef_depend_var());
			    RMLogger.warn("Use default dependent variable: " + properties.getDepend_var());

			} else {
			    List<String> depend_var = new ArrayList<String>();
			    depend_var.add(dependentVarValue);
			    checkUserImputedVars(depend_var, properties.getDef_depend_var(), properties
				    .getDef_independ_var());
			    properties.setDepend_var(depend_var);

			}

			if (independentVarList == null || independentVarList.size() == 0) {
			    // if user not input, use default vars
			    if (properties.getDef_independ_var() == null
				    || properties.getDef_independ_var().size() == 0) {
				throw new RMException(cell.getUserObject()
					+ ":  Please imput the Independent Variable in MR Model!");
			    }

			    List<String> independ_var = new ArrayList<String>();
			    for (int ti = 0, tk = properties.getDef_independ_var().size(); ti < tk; ti++) {
				String tmp = properties.getDef_independ_var().get(ti);
				if (!properties.getDepend_var().contains(tmp)) {
				    independ_var.add(tmp);
				}
			    }
			    properties.setIndepend_var(independ_var);
			    RMLogger.warn("Use default independent variable: " + properties.getIndepend_var());
			} else {
			    checkUserImputedVars(independentVarList, properties.getDef_depend_var(), properties
				    .getDef_independ_var());
			    properties.setIndepend_var(independentVarList);
			    RMLogger.info("Independent variable: " + properties.getIndepend_var());
			}

		    } else if (REQComponent.TYPE_EQUATION_SR.equals(eqitem.getKey())) {

			// get independent variable & dependent variable
			Attribute independentVar = (Attribute) cell.getDataMap().get(
				REQComponent.ATTR_EQUATION_INDEP_VAR);
			Attribute dependentVar = (Attribute) cell.getDataMap().get(REQComponent.ATTR_EQUATION_DEP_VAR);

			// null-guarded: the era demo flows (and any SR flow whose
			// params were never opened) carry no ATTR_EQUATION_* entries —
			// the unguarded reads NPE'd the whole flow build (live stack
			// 2026-11-20 01:18, RHelper.java:261). Null falls through to
			// the data-driven defaults path below, matching the MR branch.
			String dependentVarValue = dependentVar == null ? null
					: (String) dependentVar.getValue();

			String independentVarValue = independentVar == null ? null
					: (String) independentVar.getValue();

			if (dependentVarValue == null || "".equals(dependentVarValue = dependentVarValue.trim())) {
			    if (properties.getDef_depend_var() == null || properties.getDef_depend_var().size() == 0) {
				throw new RMException(cell.getUserObject()
					+ ":  Please imput the Dependent Variable in SR Model!");
			    }
			    properties.setDepend_var(properties.getDef_depend_var());
			    RMLogger.warn("Use default dependent variable: " + properties.getDepend_var());
			} else {
			    List<String> depend_var = new ArrayList<String>();
			    depend_var.add(dependentVarValue);
			    checkUserImputedVars(depend_var, properties.getDef_depend_var(), properties
				    .getDef_independ_var());
			    properties.setDepend_var(depend_var);
			}

			if (independentVarValue == null || "".equals(independentVarValue = independentVarValue.trim())) {
			    if (properties.getDef_independ_var() == null
				    || properties.getDef_independ_var().size() == 0) {
				throw new RMException(cell.getUserObject()
					+ ":  Please imput the Independent Variable in SR Model!");
			    }

			    // Use the first numeric variable for independent
			    // variable
			    List<String> independ_var = new ArrayList<String>();
			    for (int ti = 0, tk = properties.getDef_independ_var().size(); ti < tk; ti++) {
				String tmp = properties.getDef_independ_var().get(ti);
				if (!properties.getDepend_var().contains(tmp)) {
				    independ_var.add(tmp);
				    break;
				}
			    }

			    properties.setIndepend_var(independ_var);
			    RMLogger.warn("Use default independent variable: " + independ_var);
			} else {
			    List<String> independ_var = new ArrayList<String>();
			    independ_var.add(independentVarValue);

			    checkUserImputedVars(independ_var, properties.getDef_depend_var(), properties
				    .getDef_independ_var());
			    properties.setIndepend_var(independ_var);
			}
		    } else if (REQComponent.TYPE_EQUATION_SEM.equals(eqitem.getKey() + "TODO")) {// TODO
												 // remove
												 // this
												 // function
												 // temporary

			Attribute endoVar = (Attribute) cell.getDataMap().get("ENDO");
			Attribute exoVar = (Attribute) cell.getDataMap().get("EXO");

			String endoVarValue = null;
			List<String> endoList = null;
			List<String> exoVarList = null;

			List<String> equationList = new ArrayList<String>();

			for (int n = 1; n <= 10; n++) {
			    Attribute equationVar = (Attribute) cell.getDataMap().get(
				    REQComponent.ATTR_EQUATION_EQUATION + n);
			    Object equ = null;
			    if (equationVar != null)
				equ = equationVar.getValue();

			    if (equ != null && equ instanceof String && ((String) equ).trim().length() > 0)
				equationList.add(((String) equ).trim());
			}

			boolean auto = false;

			if (endoVar == null && exoVar == null && equationList.size() < 1) {
			    auto = true;
			} else {
			    if (endoVar != null)
				endoList = (List<String>) endoVar.getValue();
			    if (exoVar != null)
				exoVarList = (List<String>) exoVar.getValue();

			    if ((endoVar == null || endoList == null || endoList.size() == 0)
				    && (exoVar == null || exoVarList == null || exoVarList.size() == 0)
				    && equationList.size() < 1) {
				auto = true;
			    }

			}
			System.out.println("auto " + auto);
			if (auto) {
			    System.out.println();
			    List<String> deList = properties.getDef_depend_var();
			    List<String> inList = properties.getDef_independ_var();
			    System.out.println(deList);
			    System.out.println(inList);
			    if (null == deList || deList.size() == 0)
				throw new RMException(cell.getUserObject()
					+ ":  Please imput the Endogeneous Variable in SEM Model!");

			    if (null == inList || inList.size() == 0)
				throw new RMException(cell.getUserObject()
					+ ":  Please imput the Exogenous Variable in SEM Model!");

			    endoList = new ArrayList<String>();
			    exoVarList = new ArrayList<String>();

			    String depend = deList.get(0);
			    if (depend == null || depend.trim().length() == 0)
				throw new RMException(cell.getUserObject()
					+ ":  Please imput the Endogeneous Variable in SEM Model!");
			    else
				endoList.add(depend);

			    for (String in : inList) {
				if (in != null || in.trim().length() > 0)
				    exoVarList.add(in.trim());
			    }

			    if (exoVarList.size() == 0)
				throw new RMException(cell.getUserObject()
					+ ":  Please imput the Exogenous Variable in SEM Model!");
			    else {
				StringBuffer sb = new StringBuffer();
				sb.append(depend).append("=");
				int n = 1;
				for (String exo : exoVarList) {
				    if ((n++) == exoVarList.size())
					sb.append(exo);
				    else
					sb.append(exo).append("+");
				}

				equationList.add(sb.toString());
				properties.setExoVars(exoVarList);
				properties.setEndoVars(endoList);
				properties.setSemEquations(equationList);

			    }

			} else {

			    if (endoVar == null || endoList == null || endoList.size() == 0) {
				throw new RMException(cell.getUserObject()
					+ ":  Please imput the Endogeneous Variable in SEM Model!");
			    }

			    if (exoVar == null || exoVarList == null || exoVarList.size() == 0) {
				throw new RMException(cell.getUserObject()
					+ ":  Please imput the Exogenous Variable in SEM Model!");
			    }

			    if (equationList.size() == 0) {
				throw new RMException(cell.getUserObject()
					+ ":  Please imput structure equation in SEM Model!");
			    } else {
				checkSEMEquation(exoVarList, endoList, equationList);
				properties.setExoVars(exoVarList);
				properties.setEndoVars(endoList);
				properties.setSemEquations(equationList);

			    }
			}

			if (properties.getEndoVars() == null || properties.getEndoVars().size() < 1) {
			    throw new RMException("Endogeneous variable is not available !");
			}
			if (properties.getExoVars() == null || properties.getExoVars().size() < 1) {
			    throw new RMException("Exogenous variable is not available !");
			}
			if (properties.getSemEquations() == null || properties.getSemEquations().size() < 1) {
			    throw new RMException("Equation is not available !");
			}

			RMLogger.info("Endogeneous variable: " + properties.getEndoVars());
			RMLogger.info("Exogenous variable: " + properties.getExoVars());
			RMLogger.info("Equation variable: " + properties.getSemEquations());

			RSEMComponent sem = new RSEMComponent(cell.getKey());
			flow.addItem(sem);

		    } else if (REQComponent.TYPE_EQUATION_GLM.equals(cell.getKey())) {
			Attribute att = (Attribute) cell.getDataMap().get(REQComponent.ATTR_EQUATION_FUNC_FAMILY);
			String value = (String) att.getValue();
			if (value == null || value.trim().length() <= 0)
			    throw new RMException("Family of GLM is not available !");
			else
			    properties.setFamily(value.trim());

			// check whether the data file just include 1
			// independent variables
			if (properties.getDef_independ_var() != null && properties.getDef_independ_var().size() == 1) {
			    throw new RMException(cell.getUserObject()
				    + ":  Only Simple Regression can be selected for this data file!");
			}

			// get independent variable & dependent variable
			Attribute dependentVar = (Attribute) cell.getDataMap().get("DEPENDENT");

			String dependentVarValue = null;
			if (dependentVar != null) {
			    List<String> dependentList = (List<String>) dependentVar.getValue();
			    if (dependentList.size() > 0) {
				dependentVarValue = dependentList.get(0);
			    }
			}

			Attribute independentVar = (Attribute) cell.getDataMap().get("INDEPENDENT");

			List independentVarList = null;

			if (independentVar != null) {
			    independentVarList = (List) independentVar.getValue();
			}
			RMLogger.debug("independentVarList---->  " + independentVarList);

			if (dependentVarValue == null || "".equals(dependentVarValue = dependentVarValue.trim())) {
			    // get the first var from data file by default
			    if (properties.getDef_depend_var() == null || properties.getDef_depend_var().size() == 0) {
				throw new RMException(cell.getUserObject()
					+ ":  Please imput the Dependent Variable in MR Model!");
			    }

			    properties.setDepend_var(properties.getDef_depend_var());
			    RMLogger.warn("Use default dependent variable: " + properties.getDepend_var());

			} else {
			    List<String> depend_var = new ArrayList<String>();
			    depend_var.add(dependentVarValue);
			    checkUserImputedVars(depend_var, properties.getDef_depend_var(), properties
				    .getDef_independ_var());
			    properties.setDepend_var(depend_var);

			}

			if (independentVarList == null || independentVarList.size() == 0) {
			    // if user not input, use default vars
			    if (properties.getDef_independ_var() == null
				    || properties.getDef_independ_var().size() == 0) {
				throw new RMException(cell.getUserObject()
					+ ":  Please imput the Independent Variable in MR Model!");
			    }

			    List<String> independ_var = new ArrayList<String>();
			    for (int ti = 0, tk = properties.getDef_independ_var().size(); ti < tk; ti++) {
				String tmp = properties.getDef_independ_var().get(ti);
				if (!properties.getDepend_var().contains(tmp)) {
				    independ_var.add(tmp);
				}
			    }
			    properties.setIndepend_var(independ_var);
			    RMLogger.warn("Use default independent variable: " + properties.getIndepend_var());
			} else {
			    checkUserImputedVars(independentVarList, properties.getDef_depend_var(), properties
				    .getDef_independ_var());
			    properties.setIndepend_var(independentVarList);
			    RMLogger.info("Independent variable: " + properties.getIndepend_var());
			}

		    }

		} else if (RESComponent.TYPE_ESTIMATION.equals(cellType)) {
		    if (RESComponent.TYPE_ESTIMATION_OLS.equals(cell.getKey())) {
			RMRComponent esitem = new RMRComponent(cell.getKey(), properties);
			esitem.validation();
			flow.addItem(esitem);
		    } else if (RESComponent.TYPE_ESTIMATION_MLE.equals(cell.getKey())) {
			RMLEComponent mle = new RMLEComponent(cell.getKey(), properties);
			mle.validation();
			flow.addItem(mle);
		    } else if (RESComponent.TYPE_ESTIMATION_GLS.equals(cell.getKey())) {
			RGLSComponent gls = new RGLSComponent(cell.getKey(), properties);
			gls.validation();
			flow.addItem(gls);
		    }

		} else if (REVComponent.TYPE_EVALUATION.equals(cellType)) {

		    Attribute att = (Attribute) cell.getDataMap().get(REVComponent.ATTR_EVALUATION_LOG_FUNCTION);

		    // Evaluation rows without a logic function (e.g. the confusion
		    // matrix) have no threshold; the value only reaches the
		    // components that declare an accExpress.
		    String value = att == null ? null : (String) att.getValue();

		    if (REVComponent.TYPE_EVALUATION_RS.equals(cell.getKey())) {
			RRSquareComponent rsquare = new RRSquareComponent(cell.getKey(), value);
			rsquare.validation();
			flow.addItem(rsquare);
		    } else if (REVComponent.TYPE_EVALUATION_PV.equals(cell.getKey())) {
			RPValueComponent pvalue = new RPValueComponent(cell.getKey(), value);
			pvalue.validation();
			flow.addItem(pvalue);
		    } else if (REVComponent.TYPE_EVALUATION_RSTUD.equals(cell.getKey())) {
			RRstudentComponent rstudent = new RRstudentComponent(cell.getKey(), value);
			rstudent.validation();
			flow.addItem(rstudent);
		    } else if (REVComponent.TYPE_EVALUATION_VIF.equals(cell.getKey())) {
			RVIFComponent vif = new RVIFComponent(cell.getKey(), value);
			vif.validation();
			flow.addItem(vif);
		    } else if (REVComponent.TYPE_EVALUATION_NCV.equals(cell.getKey())) {
			RNcvComponent ncv = new RNcvComponent(cell.getKey(), value);
			ncv.validation();
			flow.addItem(ncv);
		    } else if (REVComponent.TYPE_EVALUATION_AUTOCORRECT.equals(cell.getKey())) {
			RAutoCorrectComponent auto = new RAutoCorrectComponent(cell.getKey(), value);
			auto.validation();
			flow.addItem(auto);
		    } else if (REVComponent.TYPE_EVALUATION_NORMALITY.equals(cell.getKey())) {
			RNormalityComponent norm = new RNormalityComponent(cell.getKey(), value);
			norm.validation();
			flow.addItem(norm);
		    } else if (REVComponent.TYPE_EVALUATION_NFI.equals(cell.getKey())) {
			RNFIComponent nfi = new RNFIComponent(cell.getKey(), value);
			nfi.validation();
			flow.addItem(nfi);
		    } else if (REVComponent.TYPE_EVALUATION_RMSEA.equals(cell.getKey())) {
			RRmseaComponent rmsea = new RRmseaComponent(cell.getKey(), value);
			rmsea.validation();
			flow.addItem(rmsea);
		    } else if (REVComponent.TYPE_EVALUATION_COOKS.equals(cell.getKey())) {
			RCookComponent cook = new RCookComponent(cell.getKey(), value);
			cook.validation();
			flow.addItem(cook);
		    }else if (REVComponent.TYPE_EVALUATION_DFFITS.equals(cell.getKey())) {
			RDffitsComponent dfftis = new RDffitsComponent(cell.getKey(), value);
			dfftis.validation();
			flow.addItem(dfftis);
		    }else if (REVComponent.TYPE_EVALUATION_HAT.equals(cell.getKey())) {
			RHATComponent hat = new RHATComponent(cell.getKey(), value);
			hat.validation();
			flow.addItem(hat);
		    }else if (RAccuracyComponent.TYPE_EVALUATION_ACCURACY.equals(cell.getKey())) {
			// The constructor takes (key, pred, refData, refVar,
			// accExpress): the logic-function value belongs LAST, not
			// in the pred slot.
			RAccuracyComponent acc = new RAccuracyComponent(cell.getKey(),
				paraValue(cell, RAccuracyComponent.ATTR_EVAL_PRED),
				paraValue(cell, RAccuracyComponent.ATTR_EVAL_REF_DATA),
				paraValue(cell, RAccuracyComponent.ATTR_EVAL_REF_VAR),
				value);
			acc.validation();
			flow.addItem(acc);
		    }else if (RKerasEvaluateComponent.TYPE_EVALUATION_KERAS_ACC.equals(cell.getKey())) {
			RKerasEvaluateComponent kacc = new RKerasEvaluateComponent(cell.getKey(),
				paraValue(cell, RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_ACC_EXPRESS),
				paraValue(cell, RKerasEvaluateComponent.ATTR_EVALUATION_KERAS_TASK));
			kacc.validation();
			flow.addItem(kacc);
		    }else if (RKerasConfusionComponent.TYPE_EVALUATION_KERAS_CONFUSION.equals(cell.getKey())) {
			RKerasConfusionComponent kconf = new RKerasConfusionComponent(cell.getKey(),
				paraValue(cell, RKerasConfusionComponent.ATTR_EVALUATION_KERAS_CONF_EXPRESS));
			kconf.validation();
			flow.addItem(kconf);
		    }else if (RForecastAccuracyComponent.TYPE_EVALUATION_FCAST_ACC.equals(cell.getKey())) {
			RForecastAccuracyComponent facc = new RForecastAccuracyComponent(cell.getKey(),
				paraValue(cell, RForecastAccuracyComponent.ATTR_FCAST_SERIES),
				paraValue(cell, RForecastAccuracyComponent.ATTR_FCAST_RATIO),
				paraValue(cell, RForecastAccuracyComponent.ATTR_FCAST_HORIZON),
				paraValue(cell, REVComponent.ATTR_EVALUATION_LOG_FUNCTION));
			facc.validation();
			flow.addItem(facc);
		    }else if (RXGBRMSEComponent.TYPE_EVALUATION_XGB_RMSE.equals(cell.getKey())) {
			RXGBRMSEComponent rmse = new RXGBRMSEComponent(cell.getKey(),
				paraValue(cell, RXGBRMSEComponent.ATTR_EVALUATION_XGB_PRED),
				paraValue(cell, RXGBRMSEComponent.ATTR_EVALUATION_XGB_TEST),
				paraValue(cell, RXGBRMSEComponent.ATTR_EVALUATION_XGB_TARGET),
				paraValue(cell, REVComponent.ATTR_EVALUATION_LOG_FUNCTION));
			rmse.validation();
			flow.addItem(rmse);
		    }else if (RConfusionComponent.TYPE_EVALUATION_CONFUSION.equals(cell.getKey())) {
			RConfusionComponent cm = new RConfusionComponent(cell.getKey(),
				paraValue(cell, RConfusionComponent.ATTR_EVAL_PRED),
				paraValue(cell, RConfusionComponent.ATTR_EVAL_REF_DATA),
				paraValue(cell, RConfusionComponent.ATTR_EVAL_REF_VAR));
			cm.validation();
			flow.addItem(cm);
		    }


		} else if (RModelComponent.TYPE_MODEL.equals(cellType)) {
		    if (RModelComponent.TYPE_MODEL_NN.equals(cell.getKey())) {
			RNNComponent nn = new RNNComponent(cell.getKey(),
				paraValue(cell, RNNComponent.ATTR_MODEL_FORMULA),
				paraValue(cell, RNNComponent.ATTR_MODEL_DATA),
				paraValue(cell, RNNComponent.ATTR_MODEL_SIZE),
				paraValue(cell, RNNComponent.ATTR_MODEL_MAXIT),
				paraValue(cell, RNNComponent.ATTR_MODEL_SEED),
				paraValue(cell, RNNComponent.ATTR_MODEL_VAR));
			nn.validation();
			flow.addItem(nn);
		    } else if (RModelComponent.TYPE_MODEL_PREDICT.equals(cell.getKey())) {
			RPredictComponent pred = new RPredictComponent(cell.getKey(),
				paraValue(cell, RPredictComponent.ATTR_PREDICT_MODEL_VAR),
				paraValue(cell, RPredictComponent.ATTR_PREDICT_NEWDATA),
				paraValue(cell, RPredictComponent.ATTR_PREDICT_OUTPUT));
			pred.validation();
			flow.addItem(pred);
		    } else if (RModelComponent.TYPE_MODEL_NEURALNET.equals(cell.getKey())) {
			RNeuralnetComponent nn = new RNeuralnetComponent(cell.getKey(),
				paraValue(cell, RNeuralnetComponent.ATTR_NN_FORMULA),
				paraValue(cell, RNeuralnetComponent.ATTR_NN_TRAIN),
				paraValue(cell, RNeuralnetComponent.ATTR_NN_TEST),
				paraValue(cell, RNeuralnetComponent.ATTR_NN_HIDDEN),
				paraValue(cell, RNeuralnetComponent.ATTR_NN_THRESHOLD),
				paraValue(cell, RNeuralnetComponent.ATTR_NN_STEPMAX),
				paraValue(cell, RNeuralnetComponent.ATTR_NN_SEED),
				paraValue(cell, RNeuralnetComponent.ATTR_NN_MODEL_VAR),
				paraValue(cell, RNeuralnetComponent.ATTR_NN_PREDICTION),
				paraValue(cell, RNeuralnetComponent.ATTR_NN_REFERENCE),
				paraValue(cell, RNeuralnetComponent.ATTR_NN_REFERENCE_VAR));
			nn.validation();
			flow.addItem(nn);
		    } else if (RModelComponent.TYPE_MODEL_XGB.equals(cell.getKey())) {
			RXGBComponent xgb = new RXGBComponent(cell.getKey(),
				paraValue(cell, RXGBComponent.ATTR_XGB_PREPARED),
				paraValue(cell, RXGBComponent.ATTR_XGB_TARGET),
				paraValue(cell, RXGBComponent.ATTR_XGB_FEATURES),
				paraValue(cell, RXGBComponent.ATTR_XGB_SEED),
				paraValue(cell, RXGBComponent.ATTR_XGB_ETA),
				paraValue(cell, RXGBComponent.ATTR_XGB_MAX_DEPTH));
			xgb.validation();
			flow.addItem(xgb);
		    } else if (RModelComponent.TYPE_MODEL_KERASLSTM.equals(cell.getKey())) {
			RKerasLSTMComponent lstm = new RKerasLSTMComponent(cell.getKey(),
				paraValue(cell, RKerasLSTMComponent.ATTR_KL_DENSE_UNITS),
				paraValue(cell, RKerasLSTMComponent.ATTR_KL_UNITS),
				paraValue(cell, RKerasLSTMComponent.ATTR_KL_L2),
				paraValue(cell, RKerasLSTMComponent.ATTR_KL_LEARNING_RATE),
				paraValue(cell, RKerasLSTMComponent.ATTR_KL_EPOCHS),
				paraValue(cell, RKerasLSTMComponent.ATTR_KL_BATCH_SIZE),
				paraValue(cell, RKerasLSTMComponent.ATTR_KL_SEED));
			lstm.validation();
			flow.addItem(lstm);
		    } else if (RModelComponent.TYPE_MODEL_KERAS.equals(cell.getKey())) {
			RKerasModelComponent keras = new RKerasModelComponent(cell.getKey(),
				paraValue(cell, RKerasModelComponent.ATTR_KM_HIDDEN),
				paraValue(cell, RKerasModelComponent.ATTR_KM_LEARNING_RATE),
				paraValue(cell, RKerasModelComponent.ATTR_KM_EPOCHS),
				paraValue(cell, RKerasModelComponent.ATTR_KM_BATCH_SIZE),
				paraValue(cell, RKerasModelComponent.ATTR_KM_TASK),
				paraValue(cell, RKerasModelComponent.ATTR_KM_BATCHNORM),
				paraValue(cell, RKerasModelComponent.ATTR_KM_DROPOUT));
			keras.validation();
			flow.addItem(keras);
		    } else if (RModelComponent.TYPE_MODEL_ARIMA.equals(cell.getKey())) {
			RARIMAComponent arima = new RARIMAComponent(cell.getKey(),
				paraValue(cell, RARIMAComponent.ATTR_ARIMA_SERIES),
				paraValue(cell, RARIMAComponent.ATTR_ARIMA_RATIO),
				paraValue(cell, RARIMAComponent.ATTR_ARIMA_HORIZON));
			arima.validation();
			flow.addItem(arima);
		    } else if (RModelComponent.TYPE_MODEL_MLR3.equals(cell.getKey())) {
			RMLR3Component mlr3 = new RMLR3Component(cell.getKey(),
				paraValue(cell, RMLR3Component.ATTR_MLR3_DATA),
				paraValue(cell, RMLR3Component.ATTR_MLR3_TARGET),
				paraValue(cell, RMLR3Component.ATTR_MLR3_TASK_ID),
				paraValue(cell, RMLR3Component.ATTR_MLR3_LEARNER),
				paraValue(cell, RMLR3Component.ATTR_MLR3_MEASURE),
				paraValue(cell, RMLR3Component.ATTR_MLR3_PREDICTION),
				paraValue(cell, RMLR3Component.ATTR_MLR3_PLOT_X),
				paraValue(cell, RMLR3Component.ATTR_MLR3_PLOT_Y),
				paraValue(cell, RMLR3Component.ATTR_MLR3_PLOT_RESOLUTION));
			mlr3.validation();
			flow.addItem(mlr3);
		    }

		} else if (REXComponent.TYPE_EXPLANATION.equals(cellType)) {
		    if (REXComponent.TYPE_EXPLANATION_STD.equals(cell.getKey())) {
			RSTDExComponent std = new RSTDExComponent(cell.getKey());
			flow.addItem(std);
		    } else if (REXComponent.TYPE_EXPLANATION_COM.equals(cell.getKey())) {
			RComExComponent com = new RComExComponent(cell.getKey());
			flow.addItem(com);
		    } else if (REXComponent.TYPE_EXPLANATION_CUS.equals(cell.getKey())) {
			RCusExComponent cus = new RCusExComponent(cell.getKey());
			flow.addItem(cus);
		    } else if (REXComponent.TYPE_EXPLANATION_STD4SEM.equals(cell.getKey())) {
			RSTDExComponent std = new RSTDExComponent(cell.getKey());
			flow.addItem(std);
		    } else if (REXComponent.TYPE_EXPLANATION_COM4SEM.equals(cell.getKey())) {
			RComExComponent com = new RComExComponent(cell.getKey());
			flow.addItem(com);
		    } else if (REXComponent.TYPE_EXPLANATION_CUS4SEM.equals(cell.getKey())) {
			RCusExComponent cus = new RCusExComponent(cell.getKey());
			flow.addItem(cus);
		    		    } else if (REXComponent.TYPE_EXPLANATION_MODEL.equals(cell.getKey())) {
			RModelExComponent model = new RModelExComponent(cell.getKey(),
				paraValue(cell, RAccuracyComponent.ATTR_EVAL_PRED),
				paraValue(cell, RAccuracyComponent.ATTR_EVAL_REF_DATA),
				paraValue(cell, RAccuracyComponent.ATTR_EVAL_REF_VAR),
				paraValue(cell, RModelComponent.ATTR_MODEL_VAR));
			model.validation();
			flow.addItem(model);
		    }

		}

	    }
	    flow.setProperties(properties);
	    runnableFlows.add(flow);
	}
	return runnableFlows;

    }

    private static void checkSEMEquation(List<String> exoVarList, List<String> endoList, List<String> equationList)
	    throws RMException {
	Pattern p = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_\\.]*\\s*[=]\\s*[a-zA-Z][a-zA-Z0-9_\\.]*\\s*.*");

	boolean passed = true;
	String eq = "";
	for (int i = 0; i < equationList.size(); i++) {
	    String equation = equationList.get(i);
	    Matcher m = p.matcher(equation);
	    eq = equation;
	    if (!m.matches()) {
		passed = false;
		break;
	    } else {
		String left = equation.substring(0, equation.indexOf("="));
		String right = equation.substring(equation.indexOf("=") + 1);
		int enc = 0;
		for (String endo : endoList) {
		    if (endo.equals(left.trim())) {
			enc++;
			break;
		    }
		}

		if (enc <= 0) {
		    passed = false;
		    break;
		}

		if (!right.contains("+")) {
		    int c = 0;
		    for (String endo : endoList) {
			if (endo.equals(right.trim())) {
			    c++;
			    break;
			}
		    }
		    if (c <= 0)
			for (String exo : exoVarList) {
			    if (exo.equals(right.trim())) {
				c++;
				break;
			    }
			}

		    if (c <= 0) {
			passed = false;
			break;
		    }
		} else {
		    String[] vars = right.split("\\+");
		    for (String var : vars) {
			int c = 0;
			for (String endo : endoList) {
			    if (endo.equals(var.trim())) {
				c++;
				break;
			    }
			}
			if (c <= 0)
			    for (String exo : exoVarList) {
				if (exo.equals(var.trim())) {
				    c++;
				    break;
				}
			    }

			if (c <= 0) {
			    passed = false;
			    break;
			}
		    }
		    if (!passed)
			break;
		}
	    }
	    Pattern pp = Pattern.compile("\\s+");
	    m = pp.matcher(equation);
	    equationList.set(i, m.replaceAll(""));

	}

	if (!passed)
	    throw new RMException(" '" + eq + "' is not a correct equation.");

    }

    private static void checkUserImputedVars(List<String> inputVarList, List<String> defDepend, List<String> defIndepend)
	    throws Exception {
	List<String> tmp = new ArrayList<String>();
	tmp.addAll(defDepend);
	tmp.addAll(defIndepend);
	for (int i = 0; i < inputVarList.size(); i++) {
	    String var = inputVarList.get(i);
	    if (!tmp.contains(var)) {
		RMLogger.warn("Numeric variables are " + tmp);
		throw new RMException("'" + var + "' is not a correct variable.");
	    }
	}
    }

    public static void cleanCurrentOutputWindow() {
	if (CURRENT_OUTPUT_GRAGH_WINDOW != null) {
	    CURRENT_OUTPUT_GRAGH_WINDOW.dispose();
	    CURRENT_OUTPUT_GRAGH_WINDOW = null;
	}
	if (CURRENT_OUTPUT_TEXT_WINDOW != null) {
	    CURRENT_OUTPUT_TEXT_WINDOW.dispose();
	    CURRENT_OUTPUT_TEXT_WINDOW = null;
	}

    }

    /** a cell parameter value by attribute id (null-safe empty string) */
    private static String paraValue(RMGraphCell cell, String attrId) {
	Attribute att = (Attribute) cell.getDataMap().get(attrId);
	if (att != null && att.getValue() != null) {
	    return (String) att.getValue();
	}
	return "";
    }

    /**
     * 
     * @return
     */
    public static boolean displayCurrentOutputWindow() {
	boolean ok = false;
	if (CURRENT_OUTPUT_GRAGH_WINDOW != null) {
	    CURRENT_OUTPUT_GRAGH_WINDOW.setVisible(true);
	    ok = true;
	}
	if (CURRENT_OUTPUT_TEXT_WINDOW != null) {
	    CURRENT_OUTPUT_TEXT_WINDOW.setVisible(true);
	    ok = true;
	}
	return ok;
    }

}
