package com.rm.app.r.flow;

import java.util.ArrayList;
import java.util.List;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import com.rm.app.RMAppContext;
import com.rm.app.exception.RMException;
import com.rm.app.log.RMLogger;
import com.rm.app.r.RHelper;
import com.rm.app.r.RMEngine;
import com.rm.app.r.RunSession;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.component.data.RDataCache;
import com.rm.app.r.component.data.RDataComponent;
import com.rm.app.r.component.data.RDataHelper;
import com.rm.app.r.component.estimation.RGLSComponent;
import com.rm.app.r.component.evaluation.RCookComponent;
import com.rm.app.r.component.evaluation.RDffitsComponent;
import com.rm.app.r.component.evaluation.RHATComponent;
import com.rm.app.r.component.evaluation.RPValueComponent;
import com.rm.app.r.component.evaluation.RRstudentComponent;
import com.rm.app.r.flow.output.GraphWindow;

public class RFlow {

    // the sequence on flows queue
    public int sequence = 0;

    private RFlowProperties properties;

    public RFlow(int sequence) {
	this.sequence = sequence;
    }

    public boolean hasStopCommand = false;

    private List<RComponent> items = new ArrayList<RComponent>();

    private final int MAX_LOOP_TIME = 5;

    public void addItem(RComponent item) {
	items.add(item);
    }

    private boolean executeFlow() throws Exception {
	RMEngine.MAINRCONSOLE.cleanCallBackMessage();
	boolean ret = false;
	String pngFile = RMAppContext.cachePath + properties.getSummaryParam() + ".png";

	properties.setPngFile(pngFile);

	try {
	    for (int i = 0, k = items.size(); i < k; i++) {

		RComponent item = items.get(i);
		RMLogger.debug("Rflow item " + i + "======> " + item.getKey());
		reportProgress(i + 1, k);

		// Notice that data has been load on cache.then not need to load it
		// again.
		if (RDataHelper.isDataComponent(item)) {
		    RDataComponent dataCom = (RDataComponent) item;
		    if (RDataCache.getIntance().isDataLoaded(dataCom)) {
			RMLogger.debug("Use the data on cache.");
			continue;
		    }
		}

		executeComponent(item);

		StringBuffer sb = RMEngine.MAINRCONSOLE.callBackMessage;
		RMEngine.MAINRCONSOLE.cleanCallBackMessage();
		// handle the callback
		if (hasError(sb.toString())) {
		    RMLogger.error("Error found.");
		    RMLogger.info(sb.toString());
		    return false;
		}
		int callBackCode = item.handleCallBack(sb, getProperties());
		// if the call back is from P-value,try to remove the unsuccessful
		// variables
		if (callBackCode == RComponent.REPROCESS && (item instanceof RPValueComponent)) {

		    // just do this for MR.
		    RPValueComponent pv = (RPValueComponent) item;
		    List<String> errorList = pv.getFailedVar();
		    RMLogger.debug("errorList++++++++++++++++++++++++>" + errorList);
		    if (errorList != null && errorList.size() > 0) {
			List<String> indpl = properties.getIndepend_var();
			RMLogger.debug("indpl++++++++++++++++++++++++>" + indpl);

			List<String> newIndepend = new ArrayList<String>();
			for (int ki = 0; ki < indpl.size(); ki++) {
			    String indv = indpl.get(ki);
			    if (!errorList.contains(indv)) {
				newIndepend.add(indv);
			    }

			}
			RMLogger.debug("newIndepend++++++++++++++++++++++++>" + newIndepend);
			if (newIndepend.size() > 0) {
			    properties.setIndepend_var(newIndepend);
			    properties.generateNewSummaryParam();
			    i = 0;// repeat foreach again from next by DB component
			    RMLogger.warn("Suggest to use independent variables:" + newIndepend);
			    RMLogger.info("Continue ...");

			} else {
			    RMLogger.warn("All the independent variables do not pass P-value tests");
			    JOptionPane.showMessageDialog(null, "All the independent variables do not pass P-value tests!");
			    return false;
			}
		    }

		} else if (callBackCode == RComponent.REPROCESS
			&& (item instanceof RRstudentComponent || item instanceof RCookComponent || item instanceof RDffitsComponent || item instanceof RHATComponent)) {
		    System.out.println(" ############################################################ ");
		    i = 0;
		} else if (callBackCode == RComponent.SKIP && (item instanceof RGLSComponent)) {
		    System.out.println(" ############################################################ ");
		    i = items.size() - 2;
		} else if (callBackCode == RComponent.ERROR) {
		    return false;
		}

	    }// End of for

	    ret = true;
	} finally {
	    // the flow owns the graphics device for its whole run: close it on
	    // every exit path, or a stopped/failed run leaks it to the next one
	    // (no device open is not an error — the guard keeps dev.off quiet)
	    RMEngine.execute("if (exists('dev.cur') && dev.cur() > 1) dev.off()", false);
	    try {
		Thread.sleep(RComponent.HOLD_MS);
	    } catch (InterruptedException e) {
		Thread.currentThread().interrupt();
	    }
	}

	// deal with result graph — the whole tail is Swing state, so it runs on
	// the EDT: a window shown off the EDT wedged the screen mid-session.
	// A headless run (the probe suite) has no display and skips it; the PNG
	// file itself is still written
	if (!java.awt.GraphicsEnvironment.isHeadless()) {
	    final String png = pngFile;
	    final RunSession current = RHelper.activeSession();
	    final boolean mine = current != null && current.flow == this;
	    SwingUtilities.invokeLater(new Runnable() {
		public void run() {
		    GraphWindow gw = mine
			    ? GraphWindow.forFlow(current.flowName) : new GraphWindow();
		    System.out.println("  gw.displayPng(pngFile)   " + gw.displayPng(png));
		    if (gw.displayPng(png)) {// if any graph output
			RHelper.CURRENT_OUTPUT_GRAGH_WINDOW = gw;
			if (mine) {
			    current.graphWindow = gw;
			}
		    }
		    if (RMAppContext.getRMApp() != null) {
			RMAppContext.getRMApp().setAlwaysOnTop(false);
		    }
		}
	    });
	}
	return ret;
    }

    /** Reports item i of n to the running session (i/n shows in the status chip). */
    private void reportProgress(int i, int n) {
	RunSession session = RHelper.activeSession();
	if (session != null && session.flow == this) {
	    session.progressText = session.flowName + " (" + i + "/" + n + ")";
	}
    }

    /**
     * 
     * @param item
     * @return false when terminated!
     */
    private boolean executeComponent(RComponent item) throws RMException {
	int loop_time = 0;
	String cmd = item.getRCommand(getProperties());
	if (cmd == null || "".equals(cmd.trim())) {
	    return true;

	}
	RMEngine.execute(cmd, false);
	if (item.holdedMS() > 0) {
	    while (!hasStopCommand) {
		try {
		    Thread.sleep(item.holdedMS());
		} catch (InterruptedException e) {
		    e.printStackTrace();
		    if (hasStopCommand) {// stop by user
			RMLogger.warn("Process is terminated!");
			throw new RMException("Process is terminated!");
		    }
		}
		loop_time++;
		if (RMEngine.MAINRCONSOLE.callBackMessage.length() > 0 || loop_time > MAX_LOOP_TIME) {
		    break;
		}

	    }
	}
	return true;
    }

    public boolean run() throws Exception {
	return executeFlow();

    }

    // public String getPngFile() {
    // return
    // }

    public RFlowProperties getProperties() {
	return properties;
    }

    public void setProperties(RFlowProperties properties) {
	this.properties = properties;
    }

    /**
     * 
     * @param info
     * @return
     */
    public static boolean hasError(String info) {
	if (info != null && info.indexOf("Error") == 0) {
	    return true;
	}
	return false;
    }

}
