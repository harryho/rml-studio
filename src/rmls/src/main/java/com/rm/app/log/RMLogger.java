package com.rm.app.log;

/**
 * The logger of RML Studio.
 * 
 * 
 */
public class RMLogger {

	private static final boolean isDebug = true;

	/**
	 * 
	 * @param msg
	 */
	public static void info(String msg) {
		if (msg == null) {
			return;
		}
		LogConsole.getInstance().infor(msg);
		SystemLogger.fileLogger.info(msg);

	}

	/**
	 * 
	 * @param msg
	 */
	public static void warn(String msg) {
		LogConsole.getInstance().warn(msg);
		SystemLogger.fileLogger.warn(msg);
	}

	/**
	 * 
	 * @param msg
	 */
	public static void error(String msg) {
		LogConsole.getInstance().error(msg);
		SystemLogger.fileLogger.error(msg);
	}

	/**
	 * 
	 * @param msg
	 */
	public static void debug(String msg) {
		if (isDebug) {
			// stdout vanishes under the jpackage GUI launcher (stderr has no
			// console to attach to) — debug output must live in the session
			// log to be worth anything in the packaged app (P7 lesson: run
			// failures were undebuggable until the stack reached the file).
			SystemLogger.fileLogger.debug(msg == null ? null : "Debug:  " + msg);
		}
	}

	public static void debug(Object ob) {
		if (ob != null)
			debug(ob.toString());
		else
			debug("Null");
	}

	public static void track(String mes) {

	}

	public static void cleanConsole() {
		LogConsole.getInstance().cleanConsole();
	}

}
