package com.rm.app;

import java.io.File;

import javax.swing.SwingUtilities;

import com.rm.app.log.RMLogger;
import com.rm.app.ui.action.ActionHelper;

/**
 * The studio's entry point.
 *
 * <p>A flow file passed on the command line is opened once the window is up:
 * "RMLStudio.exe path\to\flow.rmls" behaves like double-clicking the file in
 * the shell, which is what the file association does.
 */
public class Main {

	/**
	 * @param args
	 * @throws Exception
	 */
	public static void main(String[] args) throws Exception {
		new RMApp();

		if (args != null && args.length > 0 && args[0] != null
				&& !args[0].trim().isEmpty()) {
			final File flow = new File(args[0].trim());
			if (flow.isFile() && flow.getName().toLowerCase().endsWith(".rmls")) {
				// after the window is up, so the flow lands on a ready graph
				SwingUtilities.invokeLater(new Runnable() {
					public void run() {
						try {
							ActionHelper.openRFlow(flow.getAbsolutePath());
						} catch (Exception e) {
							RMLogger.warn("Open " + flow.getAbsolutePath()
									+ " failed: " + e.getMessage());
						}
					}
				});
			} else {
				RMLogger.warn("Not a flow file: " + args[0]);
			}
		}
	}

}
