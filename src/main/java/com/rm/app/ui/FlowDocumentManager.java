package com.rm.app.ui;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JOptionPane;

import org.jgraph.graph.GraphLayoutCache;

import com.rm.app.RMAppContext;
import com.rm.app.graph.RMGraph;
import com.rm.app.log.RMLogger;

/**
 * The open flows and the one in front (SPEC-flow-sessions T11b). Switching a
 * document captures the canvas leaving and installs the one arriving, so each
 * flow keeps its cells, its unsaved edits and its file.
 */
public class FlowDocumentManager {

	public static final int SAVE = 0;
	public static final int DISCARD = 1;
	public static final int CANCEL = 2;

	private final List<FlowDocument> documents = new ArrayList<FlowDocument>();

	private FlowDocument active;

	/** Told whenever the document set changes, so the strip can redraw. */
	private Runnable listener;

	public List<FlowDocument> documents() {
		return documents;
	}

	public FlowDocument active() {
		return active;
	}

	public void setListener(Runnable listener) {
		this.listener = listener;
	}

	private void fireChanged() {
		if (listener != null) {
			listener.run();
		}
	}

	/** True when the canvas in front may not be edited. */
	public static boolean isLocked() {
		FlowDocumentManager m = manager();
		return m != null && m.active != null && m.active.locked;
	}

	/** The manager of this application, or null before the studio starts. */
	public static FlowDocumentManager manager() {
		Object o = RMAppContext.get(RMAppContext.RM_FLOW_DOCUMENTS);
		return o instanceof FlowDocumentManager ? (FlowDocumentManager) o : null;
	}

	public static void install(FlowDocumentManager manager) {
		RMAppContext.set(RMAppContext.RM_FLOW_DOCUMENTS, manager);
	}

	/** The document's file is in the read-only demo library. */
	static boolean isDemoPath(String path) {
		String demoRoot = RMAppContext.rmDemoFlowPath;
		if (path == null || demoRoot == null) {
			return false;
		}
		String a = path.replace('\\', '/').toLowerCase();
		String b = demoRoot.replace('\\', '/').toLowerCase();
		if (!b.endsWith("/")) {
			b = b + "/";
		}
		return a.startsWith(b);
	}

	/**
	 * Opens a file: an already open path is focused, a new one becomes a new
	 * document. The caller's load must have installed the canvas (the open
	 * path does), so the new document takes the graph's current cache.
	 */
	public FlowDocument openLoaded(String path, boolean saved) {
		for (FlowDocument d : documents) {
			if (path != null && path.equals(d.path)) {
				// the open document keeps its own canvas (its unsaved
				// edits) - the fresh decode is dropped
				switchTo(d);
				return d;
			}
		}
		RMGraph graph = RMAppContext.getGraph();
		FlowDocument doc = new FlowDocument(path, graph.getGraphLayoutCache(),
				saved, isDemoPath(path));
		documents.add(doc);
		active = doc;
		graph.setReferXML(path);
		graph.setIsSaved(saved);
		fireChanged();
		return doc;
	}

	/** Opens an empty flow as a new document. */
	public FlowDocument newDocument() {
		RMGraph graph = RMAppContext.getGraph();
		FlowDocument doc = new FlowDocument(null, graph.getGraphLayoutCache(), true,
				false);
		documents.add(doc);
		active = doc;
		graph.setReferXML(null);
		graph.setIsSaved(true);
		fireChanged();
		return doc;
	}

	/**
	 * The document in front takes the graph's current canvas and identity.
	 * Called before the canvas is changed (a load or a new flow) - a switch
	 * never captures, or the arriving canvas would overwrite the leaving
	 * document's own.
	 */
	public void captureActive() {
		RMGraph graph = RMAppContext.getGraph();
		if (active == null || graph == null) {
			return;
		}
		active.cache = graph.getGraphLayoutCache();
		active.saved = graph.isSaved();
		active.path = graph.getReferXML();
	}

	/** Installs a document's canvas and identity. */
	public void switchTo(FlowDocument doc) {
		if (doc == null || doc == active) {
			return;
		}
		RMGraph graph = RMAppContext.getGraph();
		if (doc.cache != null) {
			com.rm.app.r.RHelper.attachCanvasCache(doc.cache);
		}
		graph.setReferXML(doc.path);
		graph.setIsSaved(doc.saved);
		active = doc;
		fireChanged();
	}

	/** The path a save writes to, or null when the document must be saved elsewhere. */
	public String saveTarget(FlowDocument doc) {
		if (doc == null) {
			return null;
		}
		if (doc.demo || doc.path == null || doc.path.trim().isEmpty()) {
			return null;
		}
		return doc.path;
	}

	/** Records the identity a save wrote back. */
	public void savedAs(FlowDocument doc, String path) {
		if (doc == null) {
			return;
		}
		doc.path = path;
		doc.demo = isDemoPath(path);
		doc.title = FlowDocument.nameOf(path);
		doc.saved = true;
		RMGraph graph = RMAppContext.getGraph();
		if (graph != null) {
			graph.setReferXML(path);
			graph.setIsSaved(true);
		}
		fireChanged();
	}

	/** Marks the document in front as changed (an edit on the canvas). */
	public void markDirty() {
		if (active != null) {
			active.saved = false;
		}
	}

	/** Locks a document while its run holds the engine. */
	public void lock(FlowDocument doc) {
		if (doc != null) {
			doc.locked = true;
			fireChanged();
		}
	}

	public void unlock(FlowDocument doc) {
		if (doc != null) {
			doc.locked = false;
			fireChanged();
		}
	}

	/** The decision to close a document with unsaved edits (Swing modal). */
	public int confirmClose(FlowDocument doc) {
		return JOptionPane.showConfirmDialog(null,
				"\"" + doc.title + "\" has unsaved changes.\nSave them?",
				"Close flow", JOptionPane.YES_NO_CANCEL_OPTION);
	}

	/** Closes a document; the answer decides what happens to unsaved edits. */
	public boolean closeDocument(FlowDocument doc, int answer) {
		if (doc == null) {
			return false;
		}
		if (!doc.saved) {
			if (answer == CANCEL) {
				return false;
			}
			if (answer == SAVE) {
				String target = saveTarget(doc);
				if (target == null) {
					// a demo or untitled document needs a name first
					target = askName(doc);
					if (target == null) {
						return false;
					}
				}
				if (!com.rm.app.io.RMXMLSaver.saveToXML(target)) {
					return false;
				}
				savedAs(doc, target);
			}
		}
		documents.remove(doc);
		if (active == doc) {
			active = null;
			if (documents.isEmpty()) {
				newDocument();
			} else {
				switchTo(documents.get(documents.size() - 1));
			}
		}
		fireChanged();
		return true;
	}

	/** Closes a document after asking. */
	public boolean closeDocument(FlowDocument doc) {
		if (doc == null) {
			return false;
		}
		int answer = doc.saved ? DISCARD : confirmClose(doc);
		return closeDocument(doc, answer);
	}

	/** The name a save-elsewhere writes to (Swing dialog). */
	public String askName(FlowDocument doc) {
		String target = doc.path;
		if (target == null || target.trim().isEmpty()) {
			target = RMAppContext.rmMyFlowPath + "flow.rmls";
		}
		String chosen = JOptionPane.showInputDialog(null,
				"Save the flow as (in My Flows):", target);
		if (chosen == null || chosen.trim().isEmpty()) {
			return null;
		}
		File f = new File(chosen.trim());
		return f.getAbsolutePath();
	}

	/** The documents with unsaved edits. */
	public List<FlowDocument> unsaved() {
		List<FlowDocument> out = new ArrayList<FlowDocument>();
		for (FlowDocument d : documents) {
			if (!d.saved) {
				out.add(d);
			}
		}
		return out;
	}

	/** Asks about every unsaved document before the application leaves. */
	public boolean confirmExit() {
		for (FlowDocument d : unsaved()) {
			int answer = confirmClose(d);
			if (answer == CANCEL) {
				return false;
			}
			if (answer == SAVE) {
				String target = saveTarget(d);
				if (target == null) {
					target = askName(d);
					if (target == null) {
						return false;
					}
				}
				if (!com.rm.app.io.RMXMLSaver.saveToXML(target)) {
					return false;
				}
				savedAs(d, target);
			}
		}
		return true;
	}
}
