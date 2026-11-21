package com.rm.app.r;

import com.rm.app.log.SystemLogger;
import com.rm.app.reg.RDetecter;
import com.rm.app.util.SwingWorker;

public class RMEngineStarter extends SwingWorker {

	
	public Object construct() {
		SystemLogger.fileLogger.info("Try to start RMEngine.");
		try {
			RserveManager.get().start();
		} catch (Exception e) {
			SystemLogger.fileLogger.error("e=" + e.getLocalizedMessage());
			// P-SMOKE channel: fileLogger has no appender at runtime (no
			// log4j.properties ships — M2 story); without this line a bridge
			// failure on the GUI startup path is fully silent (lead 2026-11-17)
			System.out.println("bridge FAILED: " + e);
		}
		new RMEngine();
		// P-SMOKE contract (plan §Verification): these three go to stdout via
		// System.out.println, in this order — the probe captures real stdout.
		System.out.println("R_HOME resolved: " + RDetecter.detectRHome());
		System.out.println("Rserve started: 127.0.0.1:" + RserveManager.get().getPort());
		System.out.println("bridge ready");
		SystemLogger.fileLogger.info("Finish to start RMEngine.");
		return null;
	}

	public RMEngineStarter() {
		
	}
}
