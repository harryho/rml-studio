package com.rm.app.ui;

import org.jgraph.graph.GraphLayoutCache;

/**
 * One open flow: the canvas as it stands, the file it belongs to, and the
 * flags that decide what may be done with it (SPEC-flow-sessions T11b).
 */
public class FlowDocument {

	/** The file this document belongs to; null for an untitled one. */
	public String path;

	/** Whether the canvas holds no unsaved change. */
	public boolean saved = true;

	/** The document's canvas. */
	public GraphLayoutCache cache;

	/** True while a run holds the engine for this document. */
	public boolean locked;

	/** True for a flow from the read-only demo library. */
	public boolean demo;

	/** The name shown on the strip. */
	public String title;

	public FlowDocument(String path, GraphLayoutCache cache, boolean saved,
			boolean demo) {
		this.path = path;
		this.cache = cache;
		this.saved = saved;
		this.demo = demo;
		this.title = nameOf(path);
	}

	public static String nameOf(String path) {
		if (path == null || path.trim().isEmpty()) {
			return "untitled";
		}
		String name = path.replace('\\', '/');
		name = name.substring(name.lastIndexOf('/') + 1);
		if (name.toLowerCase().endsWith(".rmls")) {
			name = name.substring(0, name.length() - 5);
		}
		return name;
	}

	/** The strip's label: the name, a dot when unsaved, a padlock when locked. */
	public String label() {
		return title + (locked ? " [locked]" : "") + (saved ? "" : " *");
	}
}
