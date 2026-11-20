package com.rm.app.r;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.Vector;

import com.rm.app.RMAppContext;

public class RMConsole {

	private String workspace = RMAppContext.applicationPath;

	public StringBuffer callBackMessage = new StringBuffer();
	
	private final Object lock = new Object();

	public  void cleanCallBackMessage() {
		synchronized (lock) {
			callBackMessage = new StringBuffer();
		}
	}

	public void recordCallBackMessge(String text){
		synchronized (lock) {
			callBackMessage.append(text);
		}
	}

	/**
	 * C-11 machine half: the Save-workspace answer path. The modal itself is
	 * C-11's walkthrough half and runs on the Windows desktop; headless this
	 * returns the "don't save" answer cleanly instead of throwing.
	 */
	public String saveWorkspaceAnswer() {
		String retVal = RMEngine.exit();
		if (workspace != null && retVal.indexOf('y') >= 0) {
			RMEngine.execute("save.image(\"" + workspace.replace('\\', '/')
					+ "\")", false);
			return "n\n";
		} else
			return retVal;
	}

	public void loadHistory(String filename) {
		File hist = null;
		try {
			if ((hist = new File(filename)).exists()) {
				BufferedReader reader = new BufferedReader(new FileReader(hist));
				if (RMEngine.RHISTORY == null)
					RMEngine.RHISTORY = new Vector<String>();
				while (reader.ready())
					RMEngine.RHISTORY.add(reader.readLine() + "\n");
				reader.close();
			}
		} catch (Exception e) {
			e.printStackTrace();
		}
	}
}
