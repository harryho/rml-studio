package com.rm.app.ui.action;

import java.awt.Component;
import java.awt.KeyboardFocusManager;
import java.awt.event.ActionEvent;
import java.io.File;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileFilter;
import javax.swing.tree.DefaultTreeModel;

import org.jgraph.graph.CellViewFactory;
import org.jgraph.graph.DefaultCellViewFactory;
import org.jgraph.graph.GraphLayoutCache;
import org.jgraph.graph.GraphModel;

import com.rm.app.RMAppConst;
import com.rm.app.RMAppContext;
import com.rm.app.exception.RMException;
import com.rm.app.graph.RMGraph;
import com.rm.app.graph.RMGraphCell;
import com.rm.app.graph.RMModel;
import com.rm.app.io.RMXMLLoader;
import com.rm.app.io.RMXMLSaver;
import com.rm.app.log.RMLogger;
import com.rm.app.log.SystemLogger;
import com.rm.app.r.RHelper;
import com.rm.app.r.RMEngine;
import com.rm.app.r.RunSession;
import com.rm.app.ui.FlowDocument;
import com.rm.app.ui.FlowDocumentManager;
import com.rm.app.ui.RMAppParamDialog;
import com.rm.app.ui.tool.RMFlowTreeHelper;
import com.rm.app.ui.tool.RMFlowTreeNode;
import com.rm.app.validate.RMFlowValidationMessage;
import com.rm.app.validate.RMFlowValidator;

public class ActionHelper {

	private static JFileChooser saveChooser = new JFileChooser();

	private static RMFileFilter xmlFilter = new RMFileFilter(".rmls",
			"RMLS Format (*.rmls) ");

	public static Pattern prePattern = Pattern.compile("^\\.");
	public static Pattern genNamePattern = Pattern
			.compile("[\\\\\\/\\*\\<\\>\\?\\|]");
	public static Pattern flowNamePattern = Pattern.compile("^*\\.rmls$",
			Pattern.CASE_INSENSITIVE);

	public static boolean doSaveAction() throws Exception {

		RMGraph graph = RMAppContext.getGraph();
		FlowDocumentManager documents = FlowDocumentManager.manager();
		FlowDocument doc = documents == null ? null : documents.active();

		boolean ret = false;
		RMLogger.debug("xml : " + graph.getReferXML());
		RMLogger.debug("isSaved : " + graph.isSaved());
		RMLogger.debug("isEmpty : " + graph.isEmpty());
		if (documents != null && doc != null) {
			// a demo or untitled document saves elsewhere (My Flows)
			String target = documents.saveTarget(doc);
			if (target == null) {
				if (!graph.isEmpty()) {
					doSaveAsAction();
					ret = true;
				}
				return ret;
			}
			if (!graph.isSaved()) {
				ret = RMXMLSaver.saveToXML(target);
				documents.savedAs(doc, target);
				RMLogger.info("Save to " + target);
			}
			return ret;
		}
		if (null == graph.getReferXML() && !graph.isEmpty()) {
			doSaveAsAction();
		} else if (null != graph.getReferXML() && !graph.isSaved()) {
			String fileName = RMAppContext.getGraph().getReferXML();
			ret = RMXMLSaver.saveToXML(fileName);
			RMLogger.info("Save to " + fileName);
		}

		return ret;
	}

	public static void doSaveAsAction() {
		JFrame parent = RMAppContext.getRMApp();
		saveChooser.setFileFilter(xmlFilter);
		saveChooser.addChoosableFileFilter(xmlFilter);
		String fileName = editorFileDialog(parent, "Save", "", false, new File(
				RMAppContext.rmMyFlowPath), saveChooser);
		if (null != fileName) {
			RMXMLSaver.saveToXML(fileName);
			FlowDocumentManager documents = FlowDocumentManager.manager();
			if (documents != null && documents.active() != null) {
				documents.savedAs(documents.active(), fileName);
			}
			RMLogger.info("Save to " + fileName + " successfully!");
		}

	}

	public static void doFileOpenActionWithChooser(String folder) {
		JFrame parent = RMAppContext.getRMApp();
		saveChooser.setFileFilter(xmlFilter);
		saveChooser.addChoosableFileFilter(xmlFilter);
		String fileName = editorFileDialog(parent, "Open", "", true, new File(
				folder), saveChooser);
		openRFlow(fileName);
	}

	public static void openRFlow(String fileName) {
		boolean opened = false;
		if (fileName != null) {
			try {
				if (!RMAppContext.getGraph().isEmpty()
						&& !RMAppContext.getGraph().isSaved()) {
					int returnCode = JOptionPane.showConfirmDialog(RMAppContext
							.getRMApp(), RMAppConst.MSG_CONFIRM_FOLW_SAVE_OPEN);
					if (0 == returnCode) {// yes
						doSaveAction();
					} else if (1 == returnCode) {// not
					} else if (2 == returnCode) {// cancel
						return;
					}
				}
			} catch (Exception e1) {
				e1.printStackTrace();
			}

			RHelper.hideCurrentOutputWindow();
			FlowDocumentManager documents = FlowDocumentManager.manager();
			if (documents != null) {
				documents.captureActive();
			}
			try {
				opened = RMXMLLoader.loadXML(fileName);
			} catch (Exception e) {
				// the stack must reach the file log - stderr is hidden under the launcher
				SystemLogger.fileLogger.error("open exception for " + fileName, e);
				e.printStackTrace();
				File file = new File(fileName);
				// if the file is empty, then ignore exception,otherwise alert
				// message
				if (0 == file.length()) {
					opened = true;
					// clean current workspace
					cleanCurrentSpaceToFile(null, fileName);
				} else {
					opened = false;
				}

			}
			if (opened) {
				if (documents != null) {
					documents.openLoaded(fileName, true);
				} else {
					RMAppContext.getGraph().setReferXML(fileName);
					RMAppContext.getGraph().setIsSaved(true);
				}
				RMLogger.info("Open " + fileName);
			} else {
				JOptionPane.showMessageDialog(RMAppContext.getRMApp(),
						"Open failed! File format is incorrect.", "Warning",
						JOptionPane.WARNING_MESSAGE);
				RMLogger.warn("Open " + fileName + " failed ");
			}

		}
	}

	/**
	 * clean current graph workspace, and set referring file to new workspace
	 * 
	 * @param file
	 */
	public static void cleanCurrentSpaceToFile(RMGraph graph, String file) {
		if (graph == null) {
			graph = RMAppContext.getGraph();
		}
		GraphModel model = new RMModel();
		CellViewFactory cellViewFactory = new DefaultCellViewFactory();
		GraphLayoutCache layoutCache = new GraphLayoutCache(model,
				cellViewFactory, true);
		FlowDocumentManager documents = FlowDocumentManager.manager();
		if (documents != null) {
			documents.captureActive();
		}
		RHelper.attachCanvasCache(layoutCache);
		graph.setIsSaved(false);
		graph.setReferXML(file);
		RHelper.hideCurrentOutputWindow();
		if (documents != null) {
			documents.newDocument();
		}
	}

	/** Decision codes for ▶ pressed while a session is running. */
	public static final int RUN_QUEUE = 0;
	public static final int RUN_STOP_AND_RUN = 1;
	public static final int RUN_CANCEL = 2;

	public static void doRunAction() {
		if (RHelper.isRunActive()) {
			applyRunDecision(decideRunAction());
			return;
		}
		startRun();
	}

	/** The three-way ▶-while-running answer; the probe drives {@link #applyRunDecision} directly. */
	public static int decideRunAction() {
		RunSession running = RHelper.activeSession();
		String name = running == null ? "another flow" : running.flowName;
		Object[] options = { "Queue this flow", "Stop the running flow and run this one",
				"Cancel" };
		return JOptionPane.showOptionDialog(RMAppContext.getRMApp(),
				"\"" + name + "\" is still running.\nWhat should happen to this flow?",
				"A research flow is running", JOptionPane.DEFAULT_OPTION,
				JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
	}

	/** Applies the ▶-while-running decision (probeable without a display). */
	public static void applyRunDecision(int decision) {
		if (decision == RUN_QUEUE) {
			RMGraph graph = RMAppContext.getGraph();
			String path = graph.getReferXML();
			String name = path == null ? "untitled"
					: path.replace('\\', '/').substring(
							path.replace('\\', '/').lastIndexOf('/') + 1);
			RHelper.recordQueued(name, path);
			RMLogger.info("Recorded \"" + name
					+ "\" as queued — it starts when the current run ends.");
		} else if (decision == RUN_STOP_AND_RUN) {
			RHelper.stopReasearchFlow();
			// wait off the EDT for the run to leave the engine
			Thread waiter = new Thread(new Runnable() {
				public void run() {
					long deadline = System.currentTimeMillis() + 10 * 60 * 1000L;
					while (RHelper.isRunning && System.currentTimeMillis() < deadline) {
						try {
							Thread.sleep(500);
						} catch (InterruptedException e) {
							return;
						}
					}
					SwingUtilities.invokeLater(new Runnable() {
						public void run() {
							startRun();
						}
					});
				}
			}, "stop-and-run waiter");
			waiter.setDaemon(true);
			waiter.start();
		}
		// RUN_CANCEL — nothing
	}

	/** The era ▶ body: validate, then start the run. */
	private static void startRun() {
		RMGraph graph = RMAppContext.getGraph();
		if (graph != null) {
			saveGraph4Log();
			RMLogger.cleanConsole();
			if (RMFlowValidator.isValidResearchFlow(graph)) {
				if (RMEngine.R == null) {
					RMLogger.error(RMAppConst.WARM_R_NOT_AVAILABLE_MSG);
					RMLogger.error(RMAppConst.WARM_R_NOT_AVAILABLE_DETAIL_MSG);
					return;
				}
				try {
					RHelper.runResearchFlow(RMAppContext.activeRMFlows);
				} catch (RMException re) {
					JOptionPane.showMessageDialog(null, re.getMessage());
					RMLogger.error(re.getMessage());
					RHelper.cleanRunningStatus();
					return;
				} catch (Exception e) {
					e.printStackTrace();
					RMLogger
							.error("Encounter unknown issue. Please check the flow carefully.");
					// log4j error(Object) renders toString() only — the
					// stack was never persisted (live gap, P7 2026-11-20:
					// run failures were undebuggable); pass the Throwable
					// so the file logger records the full trace. The
					// jpackage GUI launcher also drops stderr, so
					// printStackTrace alone is lost.
					SystemLogger.fileLogger.error("run failure stack", e);
					RHelper.cleanRunningStatus();
					return;
				}

			} else {
				RMLogger.warn(RMFlowValidationMessage.getErrorMessage());
				JOptionPane.showMessageDialog(null, RMFlowValidationMessage
						.getErrorMessage());
				RMFlowValidationMessage.cleanErrorMessage();
			}
		} else {

		}
	}

	/** Data-cell dialogs need the engine to list variables - refused mid-run. */
	public static boolean dataDialogAllowed() {
		return !RHelper.isRunActive();
	}

	public static void refuseDataDialog() {
		JOptionPane.showMessageDialog(null,
				"A research flow is running — the variable list needs the R engine.\n"
						+ "Wait for the run to finish, then edit this component.",
				"A research flow is running", JOptionPane.INFORMATION_MESSAGE);
	}

	public static Component getPermanentFocusOwnerOrParent() {
		Component comp = KeyboardFocusManager.getCurrentKeyboardFocusManager()
				.getPermanentFocusOwner();
		return comp;
	}

	public static boolean confirmSaveCurrentFlow(String msg) throws Exception {
		FlowDocumentManager documents = FlowDocumentManager.manager();
		if (documents != null) {
			// every unsaved flow asks before the application leaves
			return documents.confirmExit();
		}
		RMGraph graph = RMAppContext.getGraph();
		if (!graph.isSaved()) {
			int returnCode = JOptionPane.showConfirmDialog(RMAppContext
					.getRMApp(), msg);
			// era defect (user-observed 2026-11-20: selecting "No" still
			// saved the file — the YES/NO branches were inverted, and YES
			// exited WITHOUT saving). Correct semantics: YES = save then
			// proceed (abort exit if the save fails), NO = proceed without
			// saving, CANCEL = stay.
			if (0 == returnCode) {// yes
				if (!doSaveAction()) {
					return false;
				}
			} else if (1 == returnCode) {// not — proceed, do not save
			} else if (2 == returnCode) {// cancel
				return false;
			}

		}
		return true;
	}

	/**
	 * 
	 * @param event
	 */
	public static void doHelpAction(ActionEvent event) {
		String helpFile = RMAppContext.documentPath + "help.chm";
		String[] command = { "cmd.exe", "/C", helpFile };
		//String[] command = { "cmd.exe","/C","Rterm.exe --vanilla --slave < d:/load.r > d:/a.txt" };
		try {
			Runtime.getRuntime().exec(command);
//			RMLogger.debug(RMEngine.executeAndWaitReturn("Sys.getenv('R_LIBS_USER')",100, false));
			//String cmd = "load('car')";
		//	RMLogger.debug(RMEngine.executeAndWaitReturn(cmd,100, false));
//			cmd = "getwd() \n";
//			RMLogger.debug(RMEngine.executeAndWaitReturn(cmd,100, false));
			
		} catch (Exception e) {
			e.printStackTrace();
		}
	}

	//  
	public static void doRMComponentEditAction(RMGraphCell cell) {
		try {
			new RMAppParamDialog(cell);
		} catch (Exception e) {
			e.printStackTrace();
		}

	}

	public static String editorFileDialog(Component component, String title,
			String filename, boolean open, File directory, JFileChooser chooser) {

		if (chooser != null) {
			chooser.setDialogTitle(title);

			chooser.setCurrentDirectory(directory);
			return showFileChooser(component, chooser, open);
		}
		return null;
	}

	protected static String showFileChooser(Component component,
			JFileChooser chooser, boolean open) {
		int returnValue = JFileChooser.CANCEL_OPTION;
		if (open)
			returnValue = chooser.showOpenDialog(component);
		else
			returnValue = chooser.showSaveDialog(component);

		if (returnValue == JFileChooser.APPROVE_OPTION
				&& chooser.getSelectedFile() != null) {
			String filename = chooser.getSelectedFile().getAbsolutePath();
			FileFilter tmp = chooser.getFileFilter();
			if (tmp instanceof RMFileFilter) {
				RMFileFilter filter = (RMFileFilter) tmp;
				String ext = filter.getExt().toLowerCase();
				if (!open && !filename.toLowerCase().endsWith(ext))
					filename += ext;
			}
			return filename;
		}
		return null;
	}

	public static boolean isURL(Object value) {
		return (value != null && (value.toString().startsWith("http://")
				|| value.toString().startsWith("mailto:")
				|| value.toString().startsWith("ftp://")
				|| value.toString().startsWith("file:")
				|| value.toString().startsWith("https://")
				|| value.toString().startsWith("webdav://") || value.toString()
				.startsWith("webdavs://")));
	}

	protected static class RMFileFilter extends FileFilter {
		String ext = ".rmls";

		String desc = "RMLS format";

		public RMFileFilter(String ext, String desc) {
			this.ext = ext;
			this.desc = desc;
		}

		public String getExt() {
			return ext;
		}

		public boolean accept(File f) {
			return f.isDirectory() || f.getName().toLowerCase().endsWith(ext);
		}

		public String getDescription() {
			return desc;
		}

	}

	protected static void saveGraph4Log() {
		String fileName = RMAppContext.applicationPath + "/logs/graph.xml";
		RMXMLSaver.saveToXML4Log(fileName);

	}

	public static void doFTAddAction(ActionEvent e) {

		String nodeName = JOptionPane.showInputDialog(null,
				"Please enter the folder name:");

		if (nodeName != null) {
			if ("".equals(nodeName) || nodeName.trim().length() == 0) {
				JOptionPane.showMessageDialog(null,
						"Folder name can not be empty!");
			} else {

				Matcher m = prePattern.matcher(nodeName);
				Matcher m3 = genNamePattern.matcher(nodeName);
				Matcher m2 = flowNamePattern.matcher(nodeName);
				boolean result = m.find() || m3.find();

				if (result) {

					JOptionPane.showMessageDialog(null,
							"Please enter valid folder name!");
				} else if (m2.find()) {

					JOptionPane.showMessageDialog(null,
							"Please avoid \".rmls\" in the folder name!");

				} else {

					JTree flowTree = RMAppContext.flowTree;

					Object object = flowTree.getLastSelectedPathComponent();
					RMFlowTreeNode flowTreeNode = object instanceof RMFlowTreeNode ? (RMFlowTreeNode) object
							: null;

					String sPath = null;

					if (flowTreeNode != null) {
						File curDir = flowTreeNode.getFile();

						sPath = curDir.getPath() + File.separator + nodeName;
						File f = new File(sPath);

						boolean flag = false;
						if (!f.isDirectory()) {
							flag = f.mkdirs();
						}

						if (flag) {
							DefaultTreeModel model = (DefaultTreeModel) flowTree
									.getModel();
							RMFlowTreeNode node = new RMFlowTreeNode(nodeName);
							node.setFile(f);
							model.insertNodeInto(node, flowTreeNode, node
									.getChildCount());
						}
					}
				}
			}
		}

	}

	public static void doFTNewAction() {

		String nodeName = JOptionPane.showInputDialog(null,
				"Please enter the file name:");
		if (nodeName != null) {
			if ("".equals(nodeName) || nodeName.trim().length() == 0) {
				JOptionPane.showMessageDialog(null,
						"File name can not be empty!");
			} else {
				Matcher m = prePattern.matcher(nodeName);
				Matcher m3 = genNamePattern.matcher(nodeName);
				Matcher m2 = flowNamePattern.matcher(nodeName);

				boolean result = m.find() || m3.find();
				if (result) {

					JOptionPane.showMessageDialog(null,
							"Please enter valid file name!");
				} else {

					if (!m2.find()) {
						nodeName = nodeName.endsWith(".") ? nodeName
								.concat("rmls") : nodeName.concat(".rmls");
					}

					JTree flowTree = RMAppContext.flowTree;
					Object object = flowTree.getLastSelectedPathComponent();
					RMFlowTreeNode flowTreeNode = object instanceof RMFlowTreeNode ? (RMFlowTreeNode) object
							: null;

					if (flowTreeNode != null) {
						String sPath = null;
						File curDir = flowTreeNode.getFile();
						sPath = curDir.getPath() + File.separator + nodeName;
						File f = new File(sPath);

						boolean flag = false;
						if (!f.isFile()) {
							try {
								flag = f.createNewFile();
							} catch (IOException e) {
								JOptionPane
										.showMessageDialog(null,
												"You can not create a new flow! Please contact your system admin.");
								e.printStackTrace();
							}
						}

						if (flag) {
							DefaultTreeModel model = (DefaultTreeModel) flowTree
									.getModel();
							RMFlowTreeNode node = new RMFlowTreeNode(nodeName);
							node.setFile(f);
							model.insertNodeInto(node, flowTreeNode, node
									.getChildCount());
						}
					}
				}
			}
		}
	}

	public static void doFTDeleteAction() {
		JTree flowTree = RMAppContext.flowTree;
		Object object = flowTree.getLastSelectedPathComponent();
		RMFlowTreeNode flowTreeNode = object instanceof RMFlowTreeNode ? (RMFlowTreeNode) object
				: null;
		if (flowTreeNode != null) {
			String nodeName = (String) flowTreeNode.getUserObject();
			if (JOptionPane.YES_OPTION == JOptionPane.showConfirmDialog(null,
					"This action can not be recovered. Do you confirm to delete \"" + nodeName + "\" ?")) {
				String sPath = null;
				File f = flowTreeNode.getFile();
				boolean flag = false;
				if (f.exists()) {
					flag = deleteDirectory(f);
				}
				if (flag) {
					DefaultTreeModel model = (DefaultTreeModel) flowTree
							.getModel();
					model.removeNodeFromParent(flowTreeNode);
				}
			}
		}
	}

	public static void doRMFlowTreeRefresh() {

		JTree flowTree = RMAppContext.flowTree;

		String rmFlowPath = RMAppContext.rmFlowPath;
		File file = new File(rmFlowPath);
		if (!file.exists()) {
			file.mkdirs();
		}

		JTree newTree = RMFlowTreeHelper.genRMFlowTree(rmFlowPath);

		DefaultTreeModel model = (DefaultTreeModel) newTree.getModel();
		flowTree.setModel(model);
		DefaultTreeModel currModel = (DefaultTreeModel) flowTree.getModel();
		RMAppContext.set(RMAppConst.RM_FLOW_TREE, flowTree);

	}

	private static boolean deleteDirectory(File path) {
		if (path.exists() && path.isDirectory()) {
			File[] files = path.listFiles();
			for (int i = 0; i < files.length; i++) {
				if (files[i].isDirectory()) {
					deleteDirectory(files[i]);
				} else {
					files[i].delete();
				}
			}
		}
		return (path.delete());
	}

}
