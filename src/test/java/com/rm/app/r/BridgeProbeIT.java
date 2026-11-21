package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rosuda.REngine.Rserve.RConnection;

import com.rm.app.RMAppContext;

/**
 * T3 bridge probe — P-BRIDGE (C-4, C-5, C-9, C-11 machine half) + P-RSERVE (K-3).
 *
 * <p>One statement at a time through the public {@link RMEngine} static facade against the
 * out-of-process Rserve bridge ({@link RserveManager}); JRI is not reachable and not shipped.
 * The Save-workspace modal half of C-11 runs on the Windows desktop at M1-Windows — the
 * machine half here is the facade's answer path.
 *
 * <p>Requires {@code R_LIBS_USER} to point at a library that contains Rserve 1.8.19.1 (Linux:
 * the recorded baseline rlib; Windows: the user lib filled by {@code setup-r-packages.R}).
 */
public class BridgeProbeIT {

	/** Ensure the facade + out-of-process bridge are up before every method (order-independent). */
	@BeforeEach
	void ensureBridge() throws Exception {
		if (RMAppContext.applicationPath == null) {
			RMAppContext.applicationPath = new File(".").getCanonicalPath()
					.replaceAll("\\\\", "/");
		}
		// idempotent: RserveManager.start() returns the live connection when there is one
		new RMEngine();
		RConnection c = RserveManager.get().getConnection();
		assertNotNull(c, "P-BRIDGE: RserveManager.start() produced a connection");
		RMEngine.R = c;
		assertNotNull(RMEngine.MAINRCONSOLE, "P-BRIDGE: console facade present");
	}

	/**
	 * P-BRIDGE round-trip: {@code rnorm(3)} + the P-OLS statement through the facade —
	 * values within 1e-6; the printing statement's output lands non-empty on the
	 * output-only {@code callBackMessage} channel, the invisible P-OLS assignment
	 * returns {@code ""} and is proven by its recorded-baseline values
	 * (lead ruling C, 2026-11-16).
	 */
	@Test
	void roundTripThroughFacade() throws Exception {
		// --- rnorm(3) through the facade: printed output must land on the channel ---
		String echoRnorm = RMEngine.executeAndWaitReturn("rnorm(3)", 30L, false);
		assertFalse(echoRnorm.trim().isEmpty(),
				"P-BRIDGE: rnorm(3) echo non-empty, got [" + echoRnorm + "]");
		assertTrue(echoRnorm.contains("[1]"),
				"P-BRIDGE: printed vector header lands on the console channel, got ["
						+ echoRnorm + "]");

		// --- scalar round-trip within 1e-6 (C-4/C-5 facade round-trip) ---
		RMEngine.executeAndWaitReturn("probeX <- 42.5", 30L, false);
		double back = RMEngine.R.eval("probeX").asDoubles()[0];
		assertEquals(42.5, back, 1e-6, "P-BRIDGE: value round-trips within 1e-6");

		// --- P-OLS statement through the facade ---
		// probe-side fixture: the audit frame (P-IMPORT owns the app's own import path)
		RMEngine.executeAndWaitReturn(
				"audit <- read.table('demo/data/Audit.txt', header=TRUE, sep=\"\\t\")",
				30L, false);
		String echoOls = RMEngine.executeAndWaitReturn(
				"ols <- lm(Finished ~ Delay + Quality, data=audit)", 30L, false);
		// invisible assignment: the output-only channel legitimately returns ""
		// (lead ruling C) — the recorded-baseline readbacks below are the proof.
		assertFalse(echoOls.contains("Error"),
				"P-BRIDGE: P-OLS statement ran clean, echo [" + echoOls + "]");
		assertFalse(echoOls.contains("eval failed"),
				"P-BRIDGE: P-OLS statement bridged clean, echo [" + echoOls + "]");

		// recorded baseline values, within 1e-6 (plan §Recorded baseline values)
		double r2 = RMEngine.R.eval("summary(ols)$r.squared").asDoubles()[0];
		assertEquals(0.1014474631, r2, 1e-6, "P-BRIDGE: r.squared");
		double[] coef = RMEngine.R.eval("coef(ols)").asDoubles();
		assertEquals(3, coef.length, "P-BRIDGE: 3 coefficients");
		assertEquals(3.97330094, coef[0], 1e-6, "P-BRIDGE: coef[1]");
		assertEquals(-0.02353789, coef[1], 1e-6, "P-BRIDGE: coef[2]");
		assertEquals(-0.02982267, coef[2], 1e-6, "P-BRIDGE: coef[3]");
	}

	/** P-RSERVE (K-3): live RConnection + non-empty server version + clean {@code shutdown()}. */
	@Test
	void connectsToRserve() throws Exception {
		RConnection c = RMEngine.R;
		assertNotNull(c, "P-RSERVE: RConnection live");
		assertTrue(c.isConnected(), "P-RSERVE: isConnected()");
		int serverVersion = c.getServerVersion();
		assertTrue(serverVersion != 0,
				"P-RSERVE: non-empty server version, got " + serverVersion);

		// clean shutdown of the live connection (throws RserveException if not clean)
		c.shutdown();
		// reset the manager so start() relaunches, then leave the bridge healthy for every
		// later probe class in the same run (order-independent by construction).
		RserveManager.get().shutdown();
		RMEngine.R = RserveManager.get().start();
		assertTrue(RMEngine.R.isConnected(), "P-RSERVE: bridge healthy after restart");
	}

	/**
	 * P-BRIDGE exit-protocol (C-11 machine half): the Save-workspace answer path returns
	 * cleanly. Headless (surefire) the modal is impossible, so the facade answers "don't
	 * save"; the modal itself is the Windows-desktop walkthrough half (deferred to M1-Windows).
	 */
	@Test
	void saveWorkspaceAnswerReturnsCleanly() {
		String answer = RMEngine.exit();
		assertNotNull(answer, "C-11: exit() must answer");
		assertFalse(answer.isEmpty(), "C-11: exit() answer non-empty");
		assertTrue("n\n".equals(answer) || "y\n".equals(answer) || "c\n".equals(answer),
				"C-11: answer is one of the three modal codes, got [" + answer + "]");
	}

	/**
	 * P-SMOKE (C-4, K-10, K-15 M1 half): {@link RMEngineStarter#construct()} emits the
	 * three declared diagnostic lines to stdout, in order. The probe swaps in its own
	 * stream, runs the real starter, and restores — observed-then-frozen per N5.
	 */
	@Test
	void starterEmitsSmokeLines() throws Exception {
		java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
		java.io.PrintStream realOut = System.out;
		try {
			System.setOut(new java.io.PrintStream(buf, true, java.nio.charset.StandardCharsets.UTF_8));
			new RMEngineStarter().construct();
		} finally {
			System.setOut(realOut);
		}
		String smoke = buf.toString(java.nio.charset.StandardCharsets.UTF_8);
		String[] lines = smoke.split("\n");
		int iHome = -1, iStart = -1, iReady = -1;
		for (int i = 0; i < lines.length; i++) {
			String ln = lines[i].trim();   // Windows emits \r\n — an untrimmed equals never matches (R pass 2 finding, 2026-11-16)
			if (ln.startsWith("R_HOME resolved: ") && iHome < 0) iHome = i;
			else if (ln.startsWith("Rserve started: 127.0.0.1:") && iStart < 0) iStart = i;
			else if (ln.equals("bridge ready") && iReady < 0) iReady = i;
		}
		assertTrue(iHome >= 0, "P-SMOKE: 'R_HOME resolved: <home>' line present, smoke [" + smoke + "]");
		assertTrue(iStart >= 0, "P-SMOKE: 'Rserve started: 127.0.0.1:<port>' line present, smoke [" + smoke + "]");
		assertTrue(iReady >= 0, "P-SMOKE: 'bridge ready' line present, smoke [" + smoke + "]");
		assertTrue(iHome < iStart && iStart < iReady,
				"P-SMOKE: the three lines appear in declaration order, smoke [" + smoke + "]");
		// freeze the observed lines into the run record (smoke-observed.log)
		System.out.println("P-SMOKE observed: "
				+ smoke.trim().replaceAll("\n", " | "));
		// leave the bridge up for every later probe class (construct() is idempotent)
		RMEngine.R = RserveManager.get().getConnection();
		assertNotNull(RMEngine.R, "P-SMOKE: bridge live after starter construct");
	}
}
