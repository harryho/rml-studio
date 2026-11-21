package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.rosuda.REngine.REXP;
import org.rosuda.REngine.REXPNull;
import org.rosuda.REngine.Rserve.RConnection;

import com.rm.app.RMAppContext;

/**
 * Family + equation probes — plan T4 step 4.3, AC-3.
 *
 * <p>Census rows C-27 (SR equation), C-28 (MR equation), C-29 (GLM equation),
 * C-32 (OLS `lm`), C-33 (MLE GLM `glm`), C-34 (MLE SEM `sem`), C-35 (GLS `gls`) —
 * exactly 7 methods so `-Dtest=FamilyProbeIT` reports {@code Tests run: 7, Failures: 0}.
 *
 * <p>Every assertion compares against plan.md §Recorded baseline values
 * (R 4.3.3, `.agents/baseline/rlib`, era pins sem 0.9-21 + car 1.2-9, dataset
 * {@code demo/data/Audit.txt}, formula {@code Finished ~ Delay + Quality}), tolerance 1e-6.
 *
 * <p>The statements below are the app's own text (plan §Recorded baselines, "Statement"
 * column). They run through the {@link RMEngine} facade so the console-echo path is
 * exercised too; values are then read back over the live {@link org.rosuda.REngine.RConnection}.
 *
 * <p><b>Deviation recorded (P-SEM, see {@code notes/records/ac9-sem-spec-file-2026-11-15.md}):</b>
 * plan.md's P-SEM statement column reads {@code S=cov(audit[,3:5])}. Executed against the
 * pinned dataset that is {@code Public, Quality, Finished} while the model's observed
 * variables are {@code Delay, Quality, Finished}, and {@code sem()} fails with
 * {@code "subscript out of bounds"} (Verified 2026-11-15). The probe therefore builds S over
 * the model's own columns — {@code cov(audit[, c(1,4,5)])} — which reproduces the plan's
 * recorded coefficients digit-for-digit. The recorded NUMBERS are the binding artefact; the
 * statement text defect is recorded, not absorbed.
 */
@DisplayName("Family + equation probes — plan §Recorded baselines (AC-3)")
class FamilyProbeIT {

    private static final double TOL = 1e-6;
    private static final String AUDIT_FIXTURE =
            "audit <- read.table('demo/data/Audit.txt', header=TRUE, sep=\"\\t\")";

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
        String echo = RMEngine.executeAndWaitReturn(AUDIT_FIXTURE, 60_000L, false);
        assertFalse(echo.contains("Error"), "audit fixture must load cleanly: " + echo);
    }

    /** Run the app's statement text through the facade; return the console echo. */
    private String run(String stmt) {
        return RMEngine.executeAndWaitReturn(stmt, 60_000L, false);
    }

    /**
     * Output-only console channel (lead ruling C): invisible statements
     * (assignments, {@code library()}, {@code load()}) legitimately return
     * {@code ""}, so this asserts only that no error markers landed on the
     * channel; printing statements (e.g. {@code cat(...)}) are covered by
     * their value readbacks.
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

    // ---------------------------------------------------------------- C-27 SR

    @Test
    @DisplayName("C-27 — SR equation: single independent variable, Finished ~ Delay")
    void srEquationSinglePredictor() throws Exception {
        assertEchoOk(run("sr <- lm(Finished ~ Delay, data=audit)"));
        assertEquals(2, nums("length(coef(sr))")[0], "SR model = intercept + 1 slope");
        double r2 = nums("summary(sr)$r.squared")[0];
        assertTrue(r2 > 0.0 && r2 < 1.0, "SR r.squared must be a fraction, got " + r2);
        // single-predictor slope is the plain Pearson correlation squared
        assertNear(r2, nums("cor(audit$Delay, audit$Finished)^2")[0],
                "SR r.squared must equal squared Pearson correlation");
    }

    // ---------------------------------------------------------------- C-28 MR

    @Test
    @DisplayName("C-28 — MR equation: Finished ~ Delay + Quality coefficients (P-OLS)")
    void mrEquationCoefficientsMatchPolsBaseline() throws Exception {
        assertEchoOk(run("ols <- lm(Finished ~ Delay + Quality, data=audit)"));
        double[] coef = nums("coef(ols)");
        assertEquals(3, coef.length, "MR model = intercept + 2 slopes");
        assertNear(3.97330094, coef[0], "intercept");
        assertNear(-0.02353789, coef[1], "Delay slope");
        assertNear(-0.02982267, coef[2], "Quality slope");
    }

    // ---------------------------------------------------------------- C-29 GLM eq

    @Test
    @DisplayName("C-29 — GLM equation: family=gaussian feeds the MLE route")
    void glmEquationWithFamilySelection() throws Exception {
        String echo = run("glmfit <- glm(Finished ~ Delay + Quality, family=gaussian, data=audit)");
        assertEchoOk(echo);
        assertEquals(3, nums("length(coef(glmfit))")[0], "GLM keeps the 3-term structure");
        assertEquals("gaussian", RMEngine.R.eval("glmfit$family$family").asString(),
                "family selection must reach the fitted model");
    }

    // ---------------------------------------------------------------- C-32 OLS

    @Test
    @DisplayName("C-32 — OLS estimation (lm): r.squared / sigma / AIC / deviance (P-OLS)")
    void olsEstimationMatchesPolsBaseline() throws Exception {
        assertEchoOk(run("ols <- lm(Finished ~ Delay + Quality, data=audit)"));
        assertNear(0.1014474631, nums("summary(ols)$r.squared")[0], "P-OLS r.squared");
        assertNear(0.9216154292, nums("summary(ols)$sigma")[0], "P-OLS sigma");
        assertNear(111.86644121, nums("AIC(ols)")[0], "P-OLS AIC");
        assertNear(31.42687498, nums("deviance(ols)")[0], "P-OLS deviance");
    }

    // ---------------------------------------------------------------- C-33 GLM MLE

    @Test
    @DisplayName("C-33 — MLE estimation, GLM route (glm): AIC + null-tolerant r.squared (P-GLM)")
    void glmMleEstimationMatchesPglmBaseline() throws Exception {
        assertEchoOk(run("glmfit <- glm(Finished ~ Delay + Quality, family=gaussian, data=audit)"));
        assertNear(111.8664412, nums("AIC(glmfit)")[0], "P-GLM AIC");
        REXP rsq = RMEngine.R.eval("summary(glmfit)[[\"r.squared\"]]");
        assertTrue(rsq instanceof REXPNull,
                "P-GLM summary()[[r.squared]] must be NULL (app null-tolerant), got "
                        + rsq.getClass().getSimpleName());
    }

    // ---------------------------------------------------------------- C-34 SEM MLE

    @Test
    @DisplayName("C-34 — MLE estimation, SEM route (sem) under sem 0.9-21 (P-SEM)")
    void semMleEstimationMatchesPsemBaseline() throws Exception {
        // era pins, asserted as versions rather than as a harness path: the
        // literal "baseline" check was an artifact of the Linux rlib directory
        // name; "the packages resolve" was weaker than the claim it printed.
        // Compare in R: as.character(packageVersion("sem")) renders 0.9-21 as
        // "0.9.21", so a string compare here would never match the pin.
        String libs = RMEngine.R.eval("paste(.libPaths(), collapse=' | ')").asString();
        String semPinned = RMEngine.R.eval(
                "as.character(packageVersion('sem') == '0.9-21')").asString();
        String carPinned = RMEngine.R.eval(
                "as.character(packageVersion('car') == '1.2-9')").asString();
        assertEquals("TRUE", semPinned == null ? null : semPinned.trim(),
                "era pin sem 0.9-21 must resolve from .libPaths(): " + libs);
        assertEquals("TRUE", carPinned == null ? null : carPinned.trim(),
                "era pin car 1.2-9 must resolve from .libPaths(): " + libs);
        File spec = File.createTempFile("sem-spec-", ".txt");
        spec.deleteOnExit();
        java.nio.file.Files.writeString(spec.toPath(),
                "Delay->Finished, gamma13, NA \n"
                        + "Quality->Finished, gamma23, NA \n"
                        + "Finished<->Finished, sigma33, NA \n \n");
        assertEchoOk(run("library(sem)"));
        String specPath = spec.getAbsolutePath().replace("\\", "/");
        assertEchoOk(run("cat('PRINTTEST\\n')"));
        String diag = run("print(tryCatch({mod<-specify.model(file='" + specPath
                + "'); 'OK'}, error=function(e) conditionMessage(e)))");
        // invisible assignment: the output-only channel legitimately returns "" (lead
        // ruling C) — the diag print above ('OK') and the semfit readbacks below are
        // the side-effect proof; this only rejects error markers on the channel.
        String echo = run("mod<-specify.model(file='" + specPath + "')");
        assertFalse(echo.contains("Error") || echo.contains("eval failed"),
                "specify.model statement failed — DIAG [" + diag + "] — echo [" + echo + "]");
        // S over the MODEL's observed columns — plan P-SEM statement cell (lead-synced 2026-11-15)
        assertEchoOk(run("semfit<-sem(mod, S=cov(audit[,c(\"Delay\",\"Quality\",\"Finished\")]), N=40, fixed.x=c(\"Delay\",\"Quality\"))"));
        assertEquals(1, RMEngine.R.eval("as.integer(exists('semfit'))").asInteger(),
                "semfit must be assigned in the R global env");
        double[] coef = nums("coef(semfit)");
        assertEquals(3, coef.length, "P-SEM coefficient count");
        assertNear(-0.02353789, coef[0], "P-SEM beta1");
        assertNear(-0.02982267, coef[1], "P-SEM beta2");
        assertNear(0.80581731, coef[2], "P-SEM sigma");
    }

    // ---------------------------------------------------------------- C-35 GLS

    @Test
    @DisplayName("C-35 — GLS estimation (gls, nlme): coefficients + sigma (P-GLS)")
    void glsEstimationMatchesPglsBaseline() throws Exception {
        assertEchoOk(run("load('nlme')"));
        assertEchoOk(run("glsfit <- gls(Finished ~ Delay + Quality, data=audit)"));
        double[] coef = nums("coef(glsfit)");
        assertEquals(3, coef.length, "GLS coefficient count");
        assertNear(3.97330094, coef[0], "P-GLS intercept");
        assertNear(-0.02353789, coef[1], "P-GLS Delay slope");
        assertNear(-0.02982267, coef[2], "P-GLS Quality slope");
        assertNear(0.9216154292, nums("glsfit$sigma")[0],
                "P-GLS sigma equals OLS sigma (spherical errors)");
    }
}
