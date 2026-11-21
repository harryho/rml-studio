package com.rm.app.reg;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;

import com.rm.app.log.SystemLogger;
import com.rm.app.util.LogicUtil;

/** Portable R detection (plan T2): the win32 registry chain is gone, R_HOME comes from
 * the environment, then <code>R RHOME</code>, then the Windows default install paths. */
public class RDetecter {

	/** First line of <code>cmd</code>'s stdout (stderr folded in), trimmed; "" on any failure. */
	private static String run(String... cmd) {
		try {
			ProcessBuilder pb = new ProcessBuilder(cmd);
			pb.redirectErrorStream(true);
			Process p = pb.start();
			BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
			String line = r.readLine();
			r.close();
			p.waitFor();
			return line == null ? "" : line.trim();
		} catch (Exception e) {
			return "";
		}
	}

	/** R_HOME: env <code>R_HOME</code> -> <code>R RHOME</code> -> Windows default install probe. */
	public static String detectRHome() {
		String home = System.getenv("R_HOME");
		if (home != null && new File(home).isDirectory()) {
			return home;
		}
		home = run("R", "RHOME");
		if (home.length() > 0 && new File(home).isDirectory()) {
			return home;
		}
		String pf = System.getenv("ProgramFiles");
		String[] guesses = { (pf == null ? "C:\\Program Files" : pf) + "\\R",
				"C:\\Program Files\\R", "C:\\Program Files (x86)\\R" };
		for (int i = 0; i < guesses.length; i++) {
			if (new File(guesses[i], "bin\\Rscript.exe").isFile()) {
				return guesses[i];
			}
		}
		return null;
	}

	/** First <code>x.y[.z]</code> token of <code>Rscript --version</code> / <code>R --version</code>. */
	public static String detectRVersion() {
		String out = run("Rscript", "--version");
		if (out.length() == 0) {
			out = run("R", "--version");
		}
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d+(\\.\\d+)+").matcher(out);
		return m.find() ? m.group() : null;
	}

	/** @return { version, rHome } — same shape the registry chain used to return. */
	public static String[] getRVersionAndPath() {
		return new String[] { detectRVersion(), detectRHome() };
	}

	public static boolean checkRInSystemPath() {
		String[] infor = getRVersionAndPath();
		String path = infor[1];

		if (path == null || "".equals(path.trim())) {
			return false;
		}
		path = path.trim() + "\\bin";
		String pathValue = getSystemPathValue();
		return (pathValue.indexOf(path.trim()) != -1);
	}

	/** PATH is immutable per-process on every supported OS; the modal in StartupHelper is the user path. */
	public static boolean setR2SystemPath() {
		String[] infor = getRVersionAndPath();
		String version = infor[0];
		String rpath = infor[1];
		SystemLogger.fileLogger.info("Rversion: " + version);
		SystemLogger.fileLogger.info("R_path: " + rpath);
		return checkdRVersion(version);
	}

	public static String getUserPathValue() {
		String value = System.getenv("PATH");
		return value == null ? "" : value;
	}

	public static String getSystemPathValue() {
		String value = System.getenv("PATH");
		return value == null ? "" : value;
	}

	public static boolean checkdRVersion(String version) {
		if (version == null || "".equals(version)) {
			return false;
		}
		version= version.trim();
		int d1 = version.indexOf(".");
		int d2 = version.lastIndexOf(".");
		if (d1 != d2) {
			version = version.substring(0, d2)
					+ version.substring(d2+1 , version.length());
		}
		return LogicUtil.checkLogicByExpression(version, ">=2.70");//& LogicUtil.checkLogicByExpression(version, "<=2.81");
	}

	public static boolean checkdRVersion() {
		String[] infor = getRVersionAndPath();
		String version = infor[0];
		return checkdRVersion(version);
	}


	public static void main(String[] args){
		System.out.println("R_HOME=" + detectRHome());
		System.out.println("R_VERSION=" + detectRVersion());
	}

}
