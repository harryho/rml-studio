package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.rm.app.RMAppContext;
import com.rm.app.r.component.equation.REQComponent;
import com.rm.app.r.component.explanation.statement.RExCoefficientStatement;
import com.rm.app.r.component.explanation.statement.RExCoefTableStatement;
import com.rm.app.r.component.explanation.statement.RExPowerStateStatement;
import com.rm.app.r.component.explanation.statement.RExSEMNFIStatement;
import com.rm.app.r.component.explanation.statement.RExSEMRmseaStatement;
import com.rm.app.r.component.explanation.statement.RExSigStateStatement;
import com.rm.app.r.component.explanation.statement.RExResVsFitPlotStatement;
import com.rm.app.r.flow.RFlowProperties;

/**
 * Explanation-layer probes — plan T6 (C-50–C-56), 6 methods so
 * {@code -Dtest=ExplainProbeIT} reports {@code Tests run: 6, Failures: 0}:
 * P-EXPLAIN-COEF (11 values), P-EXPLAIN-CALL (call text), P-EXPLAIN-TABLE
 * (3×4 dim + values), P-EXPLAIN-POWER ({@code 5}), P-EXPLAIN-NFI/RMSEA
 * (displays {@code ""} per pinned NA baselines, one method), P-PLOT (png
 * exists, size > 0, first 4 bytes {@code 89 50 4E 47}).
 *
 * <p>Each test drives the app's OWN statement objects
 * ({@code getRCommand} → facade → {@code formatDisplay}) — the exact text the
 * product's {@code RSTDExComponent} loop would emit, without the JFrame tail.
 * The fixture is the plan's recorded baseline model (plan 217):
 * {@code ols <- lm(Finished ~ Delay + Quality, data=audit)} +
 * {@code sm <- summary(ols)}, statement params fixed to {@code ols}/{@code sm}
 * (the product's {@code RFlowProperties} would carry them per run).
 *
 * <p>All numbers are plan §Recorded baseline values (R 4.3.3,
 * {@code .agents/baseline/rlib}, era pins), tolerance 1e-6 (1e-9 where the
 * statement itself rounds to 2 digits).
 */
@DisplayName("Explanation probes — plan §Recorded baselines (C-50–C-56)")
class ExplainProbeIT {

    private static final double TOL = 1e-6;
    private static final String AUDIT_FIXTURE =
            "audit <- read.table('demo/data/Audit.txt', header=TRUE, sep=\"\\t\")";
    private static final String OLS_FIXTURE =
            "ols <- lm(Finished ~ Delay + Quality, data=audit)";

    private RFlowProperties props;

    @BeforeEach
    void ensureBridge() throws Exception {
        if (RMAppContext.applicationPath == null) {
            RMAppContext.applicationPath =
                    new File(".").getCanonicalPath().replaceAll("\\\\", "/");
        }
        new RMEngine();
        RMEngine.R = RserveManager.get().getConnection();
        assertNotNull(RMEngine.R, "Rserve connection must be live");
        assertNotNull(RMEngine.MAINRCONSOLE,
                "RMEngine.MAINRCONSOLE must be bound after RMEngine init");
        assertEchoOk(run(AUDIT_FIXTURE));
        assertEchoOk(run(OLS_FIXTURE));
        assertEchoOk(run("sm <- summary(ols)"));

        props = new RFlowProperties();
        props.setSummaryParam("ols");
        props.setSummaryResultVar("sm");
        props.setDepend_var(Arrays.asList(new String[] { "Finished" }));
        props.setIndepend_var(
                Arrays.asList(new String[] { "Delay", "Quality" }));
        props.setEqType(REQComponent.TYPE_EQUATION_MR);
        props.setPngFile("target/explain-probe-resvsfit.png");
    }

    // ------------------------------------------------------- P-EXPLAIN-COEF --

    @Test
    @DisplayName("P-EXPLAIN-COEF — vr[2:length(vr)] yields the rounded coefficients")
    void coefficientStatementEmitsRoundedCoefs() throws Exception {
        RExCoefficientStatement st = new RExCoefficientStatement();
        String cmd = st.getRCommand(props);
        assertTrue(cmd.contains("round(as.numeric(ols$coeff)"),
                "statement must round the model coefficients: " + cmd);
        String echo = run(cmd);
        assertEchoOk(echo);
        assertFalse(echo.trim().isEmpty(),
                "printing statement must return console output under ruling C");

        double[] vr = parseNums(echo);
        // ols is the lm (3 coefficients: Intercept, Delay, Quality); the
        // statement drops the intercept: vr[2:3] = [-0.02, -0.03] at 2 digits.
        double[] expected = { -0.02, -0.03 };
        assertEquals(expected.length, vr.length,
                "P-EXPLAIN-COEF value count (3-coef MR model, intercept dropped)");
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], vr[i], 1e-9, "P-EXPLAIN-COEF vr[" + i + "]");
        }

        String display = st.formatDisplay(echo, props);
        assertTrue(display.startsWith(
                "The dependent variable will be increased by"),
                "coefficient display sentence: " + display);
        assertTrue(display.contains("-0.02 as Delay increases by 1 unit"),
                "display must map vr[1] to Delay: " + display);
        assertTrue(display.contains("-0.03 as Quality increases by 1 unit."),
                "display must map vr[2] to Quality: " + display);
        System.out.println("P-EXPLAIN-COEF ok: " + Arrays.toString(vr));
    }

    // -------------------------------------------------------- P-EXPLAIN-CALL --

    @Test
    @DisplayName("P-EXPLAIN-CALL — <param>$call renders the lm call text")
    void callStatementRendersModelCall() throws Exception {
        RExSigStateStatement st = new RExSigStateStatement();
        String cmd = st.getRCommand(props);
        assertTrue(cmd.contains("ols$call"), "statement must read the call: " + cmd);
        String echo = run(cmd);
        assertEchoOk(echo);
        String flat = echo.replaceAll("\\s+", " ");
        assertTrue(flat.contains("lm(formula = Finished ~ Delay + Quality, data = audit)"),
                "P-EXPLAIN-CALL call text, got: " + echo);

        String display = st.formatDisplay(echo, props);
        assertEquals("Dependent variable Finished is significantly affected "
                + "by independent variables Delay and Quality.", display);
        System.out.println("P-EXPLAIN-CALL ok: " + flat.trim());
    }

    // ------------------------------------------------------- P-EXPLAIN-TABLE --

    @Test
    @DisplayName("P-EXPLAIN-TABLE — <resultVar>$coef is the 3x4 matrix")
    void coefTableStatementYields3x4() throws Exception {
        RExCoefTableStatement st = new RExCoefTableStatement();
        String cmd = st.getRCommand(props);
        assertEquals("sm$coef", cmd.trim(),
                "table statement must read the summary coefficients");
        String echo = run(cmd);
        assertEchoOk(echo);
        assertTrue(echo.contains("(Intercept)"),
                "printed matrix must carry the intercept row: " + echo);
        assertTrue(echo.contains("Estimate"),
                "printed matrix must carry the Estimate column: " + echo);

        int[] dim = RMEngine.R.eval("dim(sm$coef)").asIntegers();
        assertEquals(3, dim[0], "P-EXPLAIN-TABLE rows");
        assertEquals(4, dim[1], "P-EXPLAIN-TABLE cols");

        double[] estimate = RMEngine.R.eval("sm$coef[,1]").asDoubles();
        assertEquals(3, estimate.length, "P-EXPLAIN-TABLE estimate count");
        assertEquals(3.97330094, estimate[0], TOL, "estimate (Intercept)");
        assertEquals(-0.02353789, estimate[1], TOL, "estimate Delay");
        assertEquals(-0.02982267, estimate[2], TOL, "estimate Quality");

        String display = st.formatDisplay(echo, props);
        assertEquals(echo, display, "table display passes the matrix through");
        System.out.println("P-EXPLAIN-TABLE ok: dim=" + dim[0] + "x" + dim[1]);
    }

    // ------------------------------------------------------- P-EXPLAIN-POWER --

    @Test
    @DisplayName("P-EXPLAIN-POWER — round(adj.r.squared,2)*100 is 5")
    void powerStatementReportsFivePercent() throws Exception {
        RExPowerStateStatement st = new RExPowerStateStatement();
        String cmd = st.getRCommand(props);
        assertTrue(cmd.contains("sm[['adj.r.squared']]"),
                "power statement must read adj.r.squared: " + cmd);
        String echo = run(cmd);
        assertEchoOk(echo);
        double[] power = parseNums(echo);
        assertEquals(1, power.length, "P-EXPLAIN-POWER value count");
        assertEquals(5.0, power[0], 1e-9, "P-EXPLAIN-POWER");

        String display = st.formatDisplay(echo, props);
        assertEquals(
                "The fitted model has an explanatory power of 5%.", display,
                "power display sentence");
        System.out.println("P-EXPLAIN-POWER ok: " + power[0]);
    }

    // ------------------------------------------- P-EXPLAIN-NFI/RMSEA (one row) --

    @Test
    @DisplayName("P-EXPLAIN-NFI/RMSEA — NA callbacks format to empty displays")
    void semNfiRmseaDisplayEmptyStrings() throws Exception {
        ensureSemFit();
        assertEchoOk(run("semsum <- summary(semfit)"));
        RFlowProperties semProps = new RFlowProperties();
        semProps.setSummaryParam("semfit");
        semProps.setSummaryResultVar("semsum");
        semProps.setDepend_var(Arrays.asList(new String[] { "Finished" }));
        semProps.setIndepend_var(
                Arrays.asList(new String[] { "Delay", "Quality" }));

        RExSEMNFIStatement nfi = new RExSEMNFIStatement();
        String nfiEcho = run(nfi.getRCommand(semProps));
        assertEchoOk(nfiEcho);
        assertTrue(nfiEcho.contains("NA"),
                "P-SEM-NFI pinned callback is [1] NA, got: " + nfiEcho);
        assertEquals("", nfi.formatDisplay(nfiEcho, semProps),
                "NFI display must be empty for the NA value");

        RExSEMRmseaStatement rmsea = new RExSEMRmseaStatement();
        String rmseaEcho = run(rmsea.getRCommand(semProps));
        assertEchoOk(rmseaEcho);
        assertTrue(rmseaEcho.contains("NA"),
                "P-SEM-RMSEA pinned callback starts NA, got: " + rmseaEcho);
        assertEquals("", rmsea.formatDisplay(rmseaEcho, semProps),
                "RMSEA display must be empty for the NA vector");
        System.out.println("P-EXPLAIN-NFI/RMSEA ok: both displays \"\"");
    }

    // ------------------------------------------------------------- P-PLOT --

    @Test
    @DisplayName("P-PLOT — ResVsFit statement writes a valid png headlessly")
    void plotStatementWritesPng() throws Exception {
        Path png = Path.of("target/explain-probe-resvsfit.png");
        Files.deleteIfExists(png); // stale file must not mask a silent no-write

        RExResVsFitPlotStatement st = new RExResVsFitPlotStatement();
        String cmd = st.getRCommand(props);
        assertTrue(cmd.contains("png(filename = 'target/explain-probe-resvsfit.png'"),
                "plot statement must open the probe's png file: " + cmd);
        String echo = run(cmd);
        assertEchoOk(echo);
        // RSTDExComponent does not close the device — RFlow does (dev.off after
        // the statement loop); the probe mirrors that flush.
        assertEchoOk(run("dev.off()"));

        assertTrue(Files.exists(png), "P-PLOT png must exist after dev.off()");
        long size = Files.size(png);
        assertTrue(size > 0, "P-PLOT png must be non-empty");
        byte[] head = new byte[4];
        try (java.io.InputStream in = Files.newInputStream(png)) {
            assertEquals(4, in.read(head), "P-PLOT png must have a 4-byte header");
        }
        assertEquals((byte) 0x89, head[0], "PNG magic 1");
        assertEquals((byte) 0x50, head[1], "PNG magic 2");
        assertEquals((byte) 0x4E, head[2], "PNG magic 3");
        assertEquals((byte) 0x47, head[3], "PNG magic 4");
        System.out.println("P-PLOT ok: " + size + " bytes at " + png);
    }

    // ------------------------------------------------------------- helpers --

    private String run(String stmt) {
        return RMEngine.executeAndWaitReturn(stmt, 60_000L, false);
    }

    private static void assertEchoOk(String echo) {
        assertNotNull(echo, "bridge must return a console string");
        // RFlow.hasError rule: "Error" at position 0 after trim — NOT contains().
        // Legitimate output like the coefficient table carries the column
        // header "Std. Error"; a contains() check false-positives on it.
        assertFalse(echo.trim().startsWith("Error"),
                "statement must not raise an R error: " + echo);
        assertFalse(echo.contains("eval failed"),
                "statement must not fail inside the bridge: " + echo);
    }

    /** Strip R's {@code [1]} line prefixes and parse every number token. */
    private static double[] parseNums(String echo) {
        String[] tokens = echo.replaceAll("\\[1\\]", "").trim().split("\\s+");
        List<Double> vals = new ArrayList<Double>();
        for (int i = 0; i < tokens.length; i++) {
            if (tokens[i].length() == 0) {
                continue;
            }
            vals.add(Double.valueOf(tokens[i]));
        }
        double[] out = new double[vals.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = vals.get(i).doubleValue();
        }
        return out;
    }

    /**
     * P-SEM fit via the app's own AC-9 emission (same fixture as
     * EvalProbeIT): {@code library(sem)} + {@code specify.model(file=…)} +
     * positional {@code sem(mod, S, N, fixed.x)}.
     */
    private void ensureSemFit() throws Exception {
        if ("TRUE".equals(RMEngine.R.eval("as.character(exists('semfit'))").asString())) {
            return;
        }
        assertEchoOk(run("library(sem)"));
        File spec = File.createTempFile("sem-spec-", ".txt");
        spec.deleteOnExit();
        Files.writeString(spec.toPath(),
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
}
