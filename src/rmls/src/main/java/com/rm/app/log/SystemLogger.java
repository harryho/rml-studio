package com.rm.app.log;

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
		PropertyConfigurator.configure(RMAppContext.applicationPath
				+ "/log4j.properties");
		fileLogger = Logger.getLogger(SystemLogger.class);
		
	}
}
