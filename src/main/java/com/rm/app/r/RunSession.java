package com.rm.app.r;

import org.jgraph.graph.GraphLayoutCache;

import com.rm.app.r.flow.RFlow;
import com.rm.app.r.flow.output.GraphWindow;
import com.rm.app.r.flow.output.TextWindow;

/**
 * One research-flow run of this application session: the canvas exactly as it
 * stood when ▶ was pressed, the flow's path, its own output windows, its
 * state and its outcome. The canvas is free to change while the session
 * runs — the session keeps the snapshot so the user can come back to what
 * ran.
 */
public class RunSession {

	public enum State { RUNNING, QUEUED, DONE, FAILED, STOPPED }

	private static int counter = 0;

	public final int id = ++counter;

	public final String flowName;

	public final String flowPath;

	/** The canvas at ▶ (a queued session fills it when its start loads the file). */
	public volatile GraphLayoutCache snapshot;

	public volatile boolean snapshotSaved;

	public volatile String snapshotReferXML;

	public volatile State state;

	public final long startedAt = System.currentTimeMillis();

	public volatile long endedAt;

	public volatile String outcome = "";

	public volatile String progressText = "";

	volatile RMWorker worker;

	public volatile RFlow flow;

	volatile boolean stopRequested;

	public volatile TextWindow textWindow;

	public volatile GraphWindow graphWindow;

	/** The session's output windows are package state; the pane only asks. */
	public boolean hasOutputWindows() {
		return textWindow != null || graphWindow != null;
	}

	public void showOutputWindows() {
		if (textWindow != null)
			textWindow.setVisible(true);
		if (graphWindow != null)
			graphWindow.setVisible(true);
	}

	public RunSession(String flowName, String flowPath, GraphLayoutCache snapshot,
			boolean snapshotSaved, String snapshotReferXML) {
		this(flowName, flowPath, snapshot, snapshotSaved, snapshotReferXML, State.RUNNING);
	}

	public RunSession(String flowName, String flowPath, GraphLayoutCache snapshot,
			boolean snapshotSaved, String snapshotReferXML, State state) {
		this.flowName = flowName;
		this.flowPath = flowPath;
		this.snapshot = snapshot;
		this.snapshotSaved = snapshotSaved;
		this.snapshotReferXML = snapshotReferXML;
		this.state = state;
	}

	public boolean isRunning() {
		return state == State.RUNNING;
	}

	/** A queued session captures its canvas when its start loads the file. */
	public void fillSnapshot(GraphLayoutCache snapshot, boolean saved, String referXML) {
		this.snapshot = snapshot;
		this.snapshotSaved = saved;
		this.snapshotReferXML = referXML;
	}

	public boolean isFinished() {
		return state == State.DONE || state == State.FAILED || state == State.STOPPED;
	}

	public long durationMs() {
		return (endedAt > 0 ? endedAt : System.currentTimeMillis()) - startedAt;
	}

	void finish(boolean result) {
		endedAt = System.currentTimeMillis();
		if (stopRequested) {
			state = State.STOPPED;
			outcome = "stopped";
		} else if (result) {
			state = State.DONE;
			outcome = "completed";
		} else {
			state = State.FAILED;
			outcome = "failed";
		}
	}

	@Override
	public String toString() {
		return flowName + " — " + state.name().toLowerCase()
				+ (progressText.isEmpty() ? "" : " · " + progressText);
	}
}
