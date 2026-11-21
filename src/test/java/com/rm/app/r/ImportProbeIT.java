package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.rosuda.REngine.REXP;
import org.rosuda.REngine.Rserve.RConnection;

import com.rm.app.RMAppContext;
import com.rm.app.graph.Attribute;
import com.rm.app.r.component.data.RDataImportComponent;
import com.rm.app.r.flow.RFlowProperties;

/**
 * Import probe — plan §Verification P-IMPORT (exactly 1 method so
 * {@code -Dtest=ImportProbeIT} reports {@code Tests run: 1, Failures: 0}).
 *
 * <p>Builds the app's own {@link RDataImportComponent} over
 * {@code demo/data/Audit.txt} with the same {@code ATTR_DATA_MODEL_*} keys the
 * import dialog writes ({@code RMImportDataDialogBuilder}), runs
 * {@code validation()} + the component's own {@code getRCommand} statement
 * through the {@link RMEngine} facade, and asserts the plan's recorded
 * baseline: dims {@code 40 x 5}, first row {@code 62 0 0 3 1}, every column
 * numeric.
 *
 * <p><b>Documented deviation (do not edit plan.md):</b> plan row P-IMPORT
 * records the statement as {@code read.table(...)}, but the component emits
 * its own {@code read.csv('...', header=TRUE, row.names=NULL, sep='\t')} —
 * for this tab-separated headered file the two load identically, and the
 * probe pins the app's real statement path rather than the plan's shorthand.
 */
@DisplayName("Import probe — plan P-IMPORT")
class ImportProbeIT {

    private static final double TOL = 1e-6;
    private static final String DATA_CELL_KEY = "dataModel.importData";

    @BeforeEach
    void ensureBridge() throws Exception {
        if (RMAppContext.applicationPath == null) {
            RMAppContext.applicationPath =
                    new File(".").getCanonicalPath().replaceAll("\\\\", "/");
        }
        new RMEngine();
        RConnection c = RserveManager.get().getConnection();
        org.junit.jupiter.api.Assertions.assertNotNull(c,
                "Rserve connection must be live");
        RMEngine.R = c;
        org.junit.jupiter.api.Assertions.assertNotNull(RMEngine.MAINRCONSOLE,
                "RMEngine.MAINRCONSOLE must be bound after RMEngine init");
    }

    @Test
    @DisplayName("P-IMPORT — imports Audit.txt through the component statement")
    void importsAuditTxtThroughComponentStatement() throws Exception {
        Map dataMap = new HashMap();
        dataMap.put(RDataImportComponent.ATTR_DATA_MODEL_TYPE,
                attr(RDataImportComponent.ATTR_DATA_MODEL_TYPE,
                        RDataImportComponent.VALUEOF_DATA_MODEL_TYPE_RAWDATA));
        dataMap.put(RDataImportComponent.ATTR_DATA_MODEL_LOCATION,
                attr(RDataImportComponent.ATTR_DATA_MODEL_LOCATION,
                        "demo/data/Audit.txt"));
        dataMap.put(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME,
                attr(RDataImportComponent.ATTR_DATA_MODEL_DATA_NAME, "audit"));
        // separation stores the ESCAPE text "\t" (two chars) exactly as the GUI
        // dialog writes it: validation() trims the field (a raw tab trims to ""
        // and throws), and the component emits sep='\t' for R to unescape.
        dataMap.put(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION,
                attr(RDataImportComponent.ATTR_DATA_MODEL_SEPERATION, "\\t"));

        RDataImportComponent comp =
                new RDataImportComponent(DATA_CELL_KEY, dataMap);
        // validation() is throw-based: its boolean return is a vestigial
        // unconditional false (line 311) — product callers ignore it too
        // (RHelper: dataCom.validation();). Completing without an exception
        // IS the valid path.
        comp.validation();

        String cmd = comp.getRCommand(new RFlowProperties());
        assertTrue(cmd.contains("read.csv"),
                "component statement must be the read.csv import path: " + cmd);
        assertTrue(cmd.contains("demo/data/Audit.txt"),
                "component statement must target demo/data/Audit.txt: " + cmd);

        String echo = RMEngine.executeAndWaitReturn(cmd, 60_000L, false);
        assertEchoOk(echo);

        double[] dims = nums("c(dim(audit))");
        assertEquals(2, dims.length, "dim(audit) must yield rows + cols");
        assertEquals(40, dims[0], TOL, "Audit.txt must load 40 rows");
        assertEquals(5, dims[1], TOL, "Audit.txt must load 5 columns");

        double[] first = nums("as.numeric(audit[1, ])");
        double[] expectedFirst = { 62, 0, 0, 3, 1 };
        assertEquals(expectedFirst.length, first.length,
                "first row must have 5 values");
        for (int i = 0; i < expectedFirst.length; i++) {
            assertEquals(expectedFirst[i], first[i], TOL,
                    "first row value #" + i + " must match the recorded baseline");
        }

        double allNumeric = nums("all(sapply(audit, is.numeric))")[0];
        assertEquals(1.0, allNumeric, TOL,
                "every Audit.txt column must be numeric");
    }

    private static Attribute attr(String name, Object value) {
        Attribute a = new Attribute();
        a.setName(name);
        a.setValue(value);
        return a;
    }

    /**
     * Output-only console channel (lead ruling C): the import statement is an
     * invisible assignment, so the echo is legitimately {@code ""} — assert
     * only that no error markers landed; the dims/row/numeric readbacks below
     * are the side-effect proof.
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
}
