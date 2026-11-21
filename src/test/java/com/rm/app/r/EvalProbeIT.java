package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.rosuda.REngine.REXP;
import org.rosuda.REngine.Rserve.RConnection;

import com.rm.app.RMAppContext;

/**
 * Evaluation / diagnostic probes — plan T4 step 4.3, AC-3.
 *
 * <p>Census rows C-37 (r.squared), C-38 (p values), C-39 (cooks.distance),
 * C-40 (dffits), C-41 (hatvalues), C-42 (rstudent), C-43 (shapiro),
 * C-44 (car 1.2-9 vif), C-45 (car 1.2-9 ncv.test), C-46 (car 1.2-9 durbin.watson),
 * C-47 (sem NFI), C-48 (sem RMSEA) — exactly 12 methods so
 * {@code -Dtest=EvalProbeIT} reports {@code Tests run: 12, Failures: 0}.
 *
 * <p>Every assertion compares against plan.md §Recorded baseline values
 * (R 4.3.3, {@code .agents/baseline/rlib}, era pins sem 0.9-21 + car 1.2-9,
 * dataset {@code demo/data/Audit.txt}, formula {@code Finished ~ Delay + Quality}),
 * tolerance 1e-6. Statements are the app's own text run through the
 * {@link RMEngine} facade; values are read back over the live
 * {@link RConnection}.
 *
 * <p><b>P-DW (Verified):</b> {@code durbin.watson()}'s {@code dw} statistic is
 * deterministic (2.43088661, asserted unseeded); its {@code $p} is bootstrap
 * stochastic, so the probe evaluates {@code set.seed(20080420)} immediately
 * before the unseeded {@code durbin.watson(ols)$p} to reproduce 0.16600000.
 */
@DisplayName("Evaluation probes — plan §Recorded baselines (AC-3)")
class EvalProbeIT {

    private static final double TOL = 1e-6;
    private static final String AUDIT_FIXTURE =
            "audit <- read.table('demo/data/Audit.txt', header=TRUE, sep=\"\\t\")";
    private static final String OLS_FIXTURE =
            "ols <- lm(Finished ~ Delay + Quality, data=audit)";

    @BeforeEach
    void ensureBridge() throws Exception {
        if (RMAppContext.applicationPath == null) {
            RMAppContext.applicationPath =
                    new File(".").getCanonicalPath().replaceAll("\\\\", "/");
        }
        new RMEngine();
        RConnection c = RserveManager.get().getConnection();
        org.junit.jupiter.api.Assertions.assertNotNull(c, "Rserve connection must be live");
        RMEngine.R = c;
        org.junit.jupiter.api.Assertions.assertNotNull(RMEngine.MAINRCONSOLE,
                "RMEngine.MAINRCONSOLE must be bound after RMEngine init");
        assertEchoOk(run(AUDIT_FIXTURE));
        assertEchoOk(run(OLS_FIXTURE));
    }

    /** Run the app's statement text through the facade; return the console echo. */
    private String run(String stmt) {
        return RMEngine.executeAndWaitReturn(stmt, 60_000L, false);
    }

    /**
     * Output-only console channel (lead ruling C): invisible statements
     * (assignments, {@code library()}, {@code set.seed()}) legitimately
     * return {@code ""}, so this asserts only that no error markers landed
     * on the channel; printing statements get their expected tokens asserted
     * by each test's value readback.
     */
    private static void assertEchoOk(String echo) {
        assertFalse(echo.contains("Error"),
                "statement must not raise an R error: " + echo);
        assertFalse(echo.contains("eval failed"),
                "statement must not fail inside the bridge: " + echo);
    }

    private static double[] nums(String expr) throws Exception {
        REXP x = RMEngine.R.eval(expr);
        return x.asDoubles();
    }

    private static void assertNear(double expected, double actual, String what) {
        assertEquals(expected, actual, TOL, what);
    }

    private static void assertNearAll(double[] expected, double[] actual, String what) {
        assertEquals(expected.length, actual.length, what + " length");
        for (int i = 0; i < expected.length; i++) {
            assertNear(expected[i], actual[i], what + "[" + i + "]");
        }
    }

    /**
     * Build the P-SEM fit once per session using the app's own AC-9 emission:
     * {@code library(sem)} + {@code specify.model(file=…)} + positional
     * {@code sem(mod, S, N, fixed.x)} (plan T4 4.1/4.2).
     */
    private void ensureSemFit() throws Exception {
        String modVar = RMEngine.R.eval("as.character(exists('semfit'))").asString();
        if ("TRUE".equals(modVar)) {
            return;
        }
        assertEchoOk(run("library(sem)"));
        File spec = File.createTempFile("sem-spec-", ".txt");
        spec.deleteOnExit();
        java.nio.file.Files.writeString(spec.toPath(),
                "Delay->Finished, gamma13, NA \n"
                        + "Quality->Finished, gamma23, NA \n"
                        + "Finished<->Finished, sigma33, NA \n \n");
        String specPath = spec.getAbsolutePath().replace("\\", "/");
        assertEchoOk(run("mod<-specify.model(file='" + specPath + "')"));
        assertEchoOk(run("semfit<-sem(mod, S=cov(audit[,c(\"Delay\",\"Quality\",\"Finished\")]),"
                + " N=40, fixed.x=c(\"Delay\",\"Quality\"))"));
        assertEquals(1, RMEngine.R.eval("as.integer(exists('semfit'))").asInteger(),
                "semfit must be assigned in the R global env");
    }

    // ------------------------------------------------------- C-37 r.squared

    @Test
    @DisplayName("C-37 — RRsquareComponent: summary(<param>)[[\"r.squared\"]]")
    void rsqMatchesPlanBaseline() throws Exception {
        assertNear(0.1014474631, nums("summary(ols)[[\"r.squared\"]]")[0],
                "P-RSQ r.squared");
    }

    // ------------------------------------------------------------ C-38 p vals

    @Test
    @DisplayName("C-38 — RPValueComponent: summary(<param>)$coefficients p column")
    void pValuesMatchPlanBaseline() throws Exception {
        double[] p = nums("summary(ols)$coefficients[,4]");
        assertNearAll(new double[] { 0.00017248, 0.04948500, 0.76825424 }, p,
                "P-PV coefficient p column");
    }

    // -------------------------------------------------------------- C-39 cooks

    @Test
    @DisplayName("C-39 — Cook's distance, first 5 observations")
    void cooksDistanceMatchesPlanBaseline() throws Exception {
        double[] d = nums("cooks.distance(ols)[1:5]");
        assertNearAll(new double[] { 0.03117875, 0.00202402, 0.01792446, 0.00242661,
                0.03519086 }, d, "P-COOKS first 5");
    }

    // ------------------------------------------------------------- C-40 dffits

    @Test
    @DisplayName("C-40 — dffits, first 5 observations")
    void dffitsMatchesPlanBaseline() throws Exception {
        double[] d = nums("dffits(ols)[1:5]");
        assertNearAll(new double[] { -0.31232044, 0.07690639, -0.23040773, -0.08426816,
                -0.32424583 }, d, "P-DFFITS first 5");
    }

    // ----------------------------------------------------------- C-41 hatvalues

    @Test
    @DisplayName("C-41 — hatvalues, first 5 observations")
    void hatValuesMatchPlanBaseline() throws Exception {
        double[] h = nums("hatvalues(ols)[1:5]");
        assertNearAll(new double[] { 0.03635769, 0.12762165, 0.09132502, 0.07184616,
                0.11044712 }, h, "P-HAT first 5");
    }

    // ------------------------------------------------------------- C-42 rstudent

    @Test
    @DisplayName("C-42 — rstudent, first 5 observations")
    void rstudentMatchesPlanBaseline() throws Exception {
        double[] r = nums("rstudent(ols)[1:5]");
        assertNearAll(new double[] { -1.60790428, 0.20107252, -0.72678584, -0.30288079,
                -0.92020180 }, r, "P-RSTUD first 5");
    }

    // --------------------------------------------------------------- C-43 shapiro

    @Test
    @DisplayName("C-43 — shapiro.test(residuals(<param>))$p.value")
    void shapiroNormalityMatchesPlanBaseline() throws Exception {
        assertNear(0.00369432,
                nums("shapiro.test(residuals(ols))$p.value")[0], "P-NORM p.value");
    }

    // -------------------------------------------------------------- C-44 car vif

    @Test
    @DisplayName("C-44 — car 1.2-9 vif(<param>)")
    void vifMatchesPlanBaseline() throws Exception {
        assertEchoOk(run("load('car')"));
        double[] v = nums("vif(ols)");
        assertNearAll(new double[] { 1.06957837, 1.06957837 }, v, "P-VIF");
    }

    // ------------------------------------------------------------- C-45 car ncv

    @Test
    @DisplayName("C-45 — car 1.2-9 ncv.test(<param>)$p")
    void ncvTestMatchesPlanBaseline() throws Exception {
        assertEchoOk(run("load('car')"));
        assertNear(0.11928816, nums("ncv.test(ols)$p")[0], "P-NCV p");
    }

    // --------------------------------------------------- C-46 car durbin.watson

    @Test
    @DisplayName("C-46 — car 1.2-9 durbin.watson(<param>): dw statistic + seeded p")
    void durbinWatsonMatchesPlanBaseline() throws Exception {
        assertEchoOk(run("load('car')"));
        // deterministic statistic, asserted unseeded
        assertNear(2.43088661, nums("durbin.watson(ols)$dw")[0], "P-DW statistic");
        // bootstrap p: seed immediately before the unseeded call (plan P-DW row)
        assertEchoOk(run("set.seed(20080420)"));
        assertNear(0.16600000, nums("durbin.watson(ols)$p")[0], "P-DW p (seeded)");
    }

    // -------------------------------------------------------------- C-47 sem NFI

    @Test
    @DisplayName("C-47 — RNFIComponent: summary(<param>)$NFI on the saturated SEM fit")
    void semNfiMatchesPlanBaseline() throws Exception {
        ensureSemFit();
        double nfi = nums("summary(semfit)$NFI")[0];
        assertTrue(Double.isNaN(nfi),
                "P-SEM-NFI must be NA (saturated model), got " + nfi);
    }

    // ----------------------------------------------------------- C-48 sem RMSEA

    @Test
    @DisplayName("C-48 — RRmseaComponent: summary(<param>)$RMSEA on the saturated SEM fit")
    void semRmseaMatchesPlanBaseline() throws Exception {
        ensureSemFit();
        double[] rmsea = nums("summary(semfit)$RMSEA");
        assertEquals(4, rmsea.length, "P-SEM-RMSEA component count");
        assertTrue(Double.isNaN(rmsea[0]), "P-SEM-RMSEA[1] must be NA, got " + rmsea[0]);
        assertTrue(Double.isNaN(rmsea[1]), "P-SEM-RMSEA[2] must be NA, got " + rmsea[1]);
        assertTrue(Double.isNaN(rmsea[2]), "P-SEM-RMSEA[3] must be NA, got " + rmsea[2]);
        assertNear(0.9, rmsea[3], "P-SEM-RMSEA[4]");
    }
}
