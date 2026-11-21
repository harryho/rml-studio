package com.rm.app.log;

import java.io.File;

import org.apache.log4j.Logger;
import org.apache.log4j.PropertyConfigurator;

import com.rm.app.RMAppContext;

public class SystemLogger {

	public static Logger fileLogger;
	static {
		// The appender path in log4j.properties is ${rmls.home}/logs/... so the
		// log lands at the application root, not at whatever working directory
		// the launcher happened to inherit.
		System.setProperty("rmls.home", RMAppContext.applicationPath);
		// Shipped configuration lives in config/ so it stays user-editable
		// without a rebuild. The root-level file is the pre-restructure
		// location; keep reading it so an already-installed image keeps
		// logging after an upgrade.
		File config = new File(RMAppContext.applicationPath,
				"config" + File.separator + "log4j.properties");
		if (!config.isFile()) {
			config = new File(RMAppContext.applicationPath, "log4j.properties");
		}
		PropertyConfigurator.configure(config.getAbsolutePath());
		fileLogger = Logger.getLogger(SystemLogger.class);
		
	}
}
