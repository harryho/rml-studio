package com.rm.app;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.swing.AbstractButton;
import javax.swing.JTree;

import org.jgraph.JGraph;

import com.rm.app.graph.RMGraph;
import com.rm.app.graph.RMGraphCell;
import com.rm.app.ui.tool.RMAppDocumentBuilder;
import com.rm.app.ui.tool.RMAppKit;
import com.rm.app.util.RMGraphDropTargetAdapter;

public class RMAppContext extends RMAppConst {

	private static Map map = new HashMap();

	public static RMGraphCell cell;

	public static boolean treeDragged;

	public static Object rmGraphListener = new RMGraphDropTargetAdapter();

	public static JGraph activeGraph;

	public static String applicationPath = null;

	public static String documentPath = null;

	public static List activeRMFlows = null;

	public static Map persistenceDelegates = new HashMap();

	public static String cachePath = null;

	public static String rmFlowPath = null;

	public static String rmMyFlowPath = null;

	public static String rmCompanyFlowPath = null;

	public static String rmDemoFlowPath = null;
	
	public static String graphvizPath = null;

	public static AbstractButton runButton = null;

	public static AbstractButton stopButton = null;

	public static JTree flowTree = null;

	public static String R_VERSION = "";
	


	/** Ancestors tried above the code source before falling back to the CWD. */
	private static final int MAX_ROOT_WALK_UP = 4;

	static {
		File a = new File(resolveApplicationRoot());
		applicationPath = a.getAbsolutePath().replaceAll("\\\\", "/");

		documentPath = applicationPath + "/" + "doc" + "/";

		cachePath = applicationPath + "/" + "cache" + "/";

		rmFlowPath = applicationPath + "/" + "rmflow" + "/";

		rmMyFlowPath = applicationPath + "/" + "rmflow" + "/" + "My Flows"
				+ "/";

		rmCompanyFlowPath = applicationPath + "/" + "rmflow" + "/"
				+ "Company Flows" + "/";

		rmDemoFlowPath = applicationPath + "/" + "demo" + "/" + "flows" + "/";
		
		graphvizPath=applicationPath + "/" + "gvz" + "/"+ "bin" + "/";

		a = new File(cachePath);
		if (!a.exists()) {
			a.mkdirs();
		}

		// the rolling file appender writes under <root>/logs; FileAppender does
		// not create parent directories, so a dev run without them logged
		// nowhere (the image gets the directory from build-win.cmd).
		a = new File(applicationPath + "/logs");
		if (!a.exists()) {
			a.mkdirs();
		}

		// The flow tree walks rmflow/ (a missing dir NPEs dir.list()) and
		// Save/Open default into these stores, so a fresh checkout must
		// self-heal them like cache/ above. rmflow/ holds only user-created
		// flows; the demo library lives in demo/flows and ships with the
		// repo — it is never created here (Harry 2026-11-22).
		a = new File(rmFlowPath);
		if (!a.exists()) {
			a.mkdirs();
		}
		a = new File(rmMyFlowPath);
		if (!a.exists()) {
			a.mkdirs();
		}
		a = new File(rmCompanyFlowPath);
		if (!a.exists()) {
			a.mkdirs();
		}
	}

	/**
	 * Resolves the application root. The previous fix hopped exactly one level
	 * and only when the code-source directory was literally <code>app</code> or
	 * <code>target</code>, so an IDE or Maven run (code source
	 * <code>target/classes</code>) resolved the root to the classes directory:
	 * the flow tree was empty and <code>log4j.properties</code> was never found.
	 *
	 * <p>Priority: <code>RMLS_HOME</code> -> the first ancestor of the code
	 * source that looks like a root -> the era CWD behaviour.
	 */
	static String resolveApplicationRoot() {
		String root = System.getenv("RMLS_HOME");
		if (root != null && root.trim().length() > 0) {
			return root;
		}
		try {
			java.net.URI loc = RMAppContext.class.getProtectionDomain()
					.getCodeSource().getLocation().toURI();
			File base = new File(loc);
			if (base.isFile()) {
				base = base.getParentFile(); // <image>/app/x.jar
			}
			if (base != null && base.isDirectory()) {
				String found = findRoot(base, MAX_ROOT_WALK_UP);
				if (found != null) {
					return found;
				}
			}
		} catch (Exception e) {
			// Do NOT touch SystemLogger here: its static initialiser reads
			// applicationPath, which is still null while this class initialises,
			// so the logger would configure "null/log4j.properties", lose its
			// appenders permanently, and swallow this very warning.
			System.err.println("RMLS: app root: code source lookup failed (" + e + ")");
		}
		return new File("").getAbsolutePath();
	}

	/**
	 * Walks from {@code start} up to {@code maxUp} parents and returns the first
	 * directory carrying a root marker, or {@code null} when there is none.
	 */
	static String findRoot(File start, int maxUp) {
		File dir = start;
		for (int i = 0; dir != null && i <= maxUp; i++) {
			if (looksLikeRoot(dir)) {
				return dir.getAbsolutePath();
			}
			dir = dir.getParentFile();
		}
		return null;
	}

	private static boolean looksLikeRoot(File dir) {
		return new File(dir, "pom.xml").isFile()
				|| new File(dir, "demo").isDirectory()
				|| new File(dir, "rmflow").isDirectory()
				|| new File(dir, "config" + File.separator + "log4j.properties")
						.isFile();
	}

	public Map getAll() {
		return map;
	}

	public static void set(Object key, Object value) {
		map.put(key, value);
	}

	public static Object get(Object key) {
		return map.get(key);
	}

	public static RMAppKit getKit() {
		return (RMAppKit) map.get(RM_APP_KIT);
	}

	public static RMAppDocumentBuilder getRMAppSettings() {
		return (RMAppDocumentBuilder) map.get(RM_APP_SETTINGS);
	}

	public static RMGraph getGraph() {
		return (RMGraph) map.get(RM_GRAPH);
	}

	public static RMApp getRMApp() {
		return (RMApp) map.get(RM_APP);
	}

}
