package com.rm.app.r;

import java.io.File;
import java.util.Vector;

import javax.swing.JOptionPane;

import org.rosuda.REngine.REXP;
import org.rosuda.REngine.Rserve.RConnection;

import com.rm.app.RMAppContext;
import com.rm.app.log.RMLogger;
import com.rm.app.log.SystemLogger;

/**
 * 
 * 
 */
public class RMEngine {

	public static Vector<String> RHISTORY = new Vector<String>();

	public static RConnection R = null;

	public static RMConsole MAINRCONSOLE = null;

	/**
	 * Serialises every R round-trip: a running session's worker owns the
	 * engine, and no EDT-side probe (a variable listing, a device query) may
	 * interleave with its traffic. The dialogs that would need the engine
	 * mid-run are refused upstream, so the only contention is the session
	 * itself.
	 */
	private static final Object R_LOCK = new Object();

	public RMEngine() {
		init();
	}

	private void init() {
		MAINRCONSOLE = new RMConsole();
		try {
			R = RserveManager.get().start();
		} catch (Exception e) {
			SystemLogger.fileLogger.error("e=" + e.getLocalizedMessage());
		}
		RMLogger.info("R version is " + RMAppContext.R_VERSION);
		initialREnv();
	}

	/**
	 * Load all necessary function when start
	 */
	private void initialREnv() {
		execute("setwd('" + RMAppContext.applicationPath + "')", false);
		execute("Sys.setenv(LANGUAGE='en')", false);

		// use as library()
		String loadLibFunc = "load<-function(lib){vc <- c(.libPaths(),'$VISTA_LIB_PATH'); for ( k in 1 : length(vc)) { pgk <-  paste(vc[k], '/', sep = ''); pgk <-  paste(pgk, lib, sep = '');  if( file.exists(pgk)){ t<-try(library(lib, pos=2, lib.loc=vc[k], character.only=TRUE)); break;} } }";
		String userHome = System.getProperty("user.home")+"/My Documents/R/win-library/2.8";
		userHome = userHome.replaceAll("\\\\", "\\/");
		File file = new File(userHome);
		if(file.isDirectory()){
			loadLibFunc = loadLibFunc.replace("$VISTA_LIB_PATH", userHome);
		}else {
			loadLibFunc = loadLibFunc.replace("$VISTA_LIB_PATH", "");
		}
		execute(loadLibFunc, false);
	}

	/**
	 * 
	 * @param cmd
	 * @param seconds
	 * @param addToHist
	 * @return
	 */
	public static String executeAndWaitReturn(String cmd, long seconds,
			boolean addToHist) {

		MAINRCONSOLE.cleanCallBackMessage();
		if (null == cmd || "".equals(cmd))
			return "";
		execute(cmd, addToHist);
		return MAINRCONSOLE.callBackMessage.toString();
	}

	/**
	 * Execute a command and add it into history.
	 * 
	 * @param cmd
	 *            command for execution
	 * @param addToHist
	 *            indicates wether the command should be added to history or not
	 */
	public static void execute(String cmd, boolean addToHist) {
		RMLogger.debug("RMEngine.execute:" + cmd);
		MAINRCONSOLE.cleanCallBackMessage();
		if (cmd == null || "".equals(cmd)) {
			return;
		}
		if (addToHist && RMEngine.RHISTORY.size() == 0)
			RMEngine.RHISTORY.add(cmd);
		else if (addToHist && cmd.trim().length() > 0
				&& RMEngine.RHISTORY.size() > 0
				&& !RMEngine.RHISTORY.lastElement().equals(cmd.trim()))
			RMEngine.RHISTORY.add(cmd);

		// out-of-process bridge: append R's printed console output to
		// callBackMessage — output only, exactly as ca148fc's rWriteConsole
		// did (no command echo); on eval failure the Rserve failure text lands
		// on the same channel, closest to JRI where R's error text hit the
		// console (lead ruling C, 2026-11-16).
		StringBuilder echo = new StringBuilder();
		synchronized (R_LOCK) {
			if (R != null) {
				try {
					REXP out = R.eval("capture.output({\n" + cmd + "\n})");
					String[] lines = (out == null) ? null : out.asStrings();
					if (lines != null) {
						for (int i = 0; i < lines.length; i++) {
							echo.append(lines[i]).append('\n');
						}
					}
				} catch (Exception e) {
					echo.append(e.getMessage() == null ? e.toString() : e.getMessage())
							.append('\n');
				}
			}
		}
		MAINRCONSOLE.recordCallBackMessge(echo.toString());
	}

	public static String exit() {
		if (java.awt.GraphicsEnvironment.isHeadless()) {
			// machine-evidence path: no modal is possible headless, so the
			// Save-workspace answer returns cleanly as "don't save" (C-11's
			// modal half runs on the Windows desktop at M1-Windows).
			return "n\n";
		}
		int exit = JOptionPane.showConfirmDialog(null, "Save workspace?",
				"Close RML Studio", JOptionPane.YES_NO_CANCEL_OPTION,
				JOptionPane.QUESTION_MESSAGE);

		if (exit == 0) {
			return "y\n";
		} else if (exit == 1) {
			return "n\n";
		} else
			return "c\n";
	}

}
