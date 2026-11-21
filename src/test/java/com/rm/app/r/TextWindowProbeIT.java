package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.rm.app.RMAppConst;
import com.rm.app.RMAppContext;
import com.rm.app.r.component.RComponent;
import com.rm.app.r.component.equation.REQComponent;
import com.rm.app.r.component.explanation.RSTDExComponent;
import com.rm.app.r.flow.RFlowProperties;
import com.rm.app.r.flow.output.TextWindow;

/**
 * P-TEXTWIN — plan T6 (C-57/C-58 machine halves), 1 method so
 * {@code -Dtest=TextWindowProbeIT} reports {@code Tests run: 1, Failures: 0}.
 *
 * <p>Two halves in one method: (a) the explanation component's statement loop
 * ({@code RSTDExComponent.handleCallBack}) appends its formatted console
 * output into the {@code TextWindow.info} static buffer — asserted WITHOUT
 * constructing the JFrame ({@code display()} is Swing and must not run
 * headless); (b) the window's icon image resource path
 * ({@code RMAppConst.LOGO_TITLE_IMG}) resolves from the classpath and reads
 * non-empty headlessly — what the {@code TextWindow} ctor consumes
 * ({@code getResource} → {@code ImageIcon}) before any GUI use.
 *
 * <p>The component loop runs the full MR statement set (SUM_SETTER, SIG,
 * POWER, COEF_TABLE, COEF_STATE, PLOT_RES_VS_FIT) through the facade — same
 * fixture as ExplainProbeIT / plan 217 ({@code ols}/{@code sm}); the plot
 * device is flushed with {@code dev.off()} afterwards, mirroring
 * {@code RFlow.executeFlow}'s post-loop close.
 */
@DisplayName("TextWindow probe — plan P-TEXTWIN (C-57/C-58)")
class TextWindowProbeIT {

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
        String audit = RMEngine.executeAndWaitReturn(
                "audit <- read.table('demo/data/Audit.txt', header=TRUE, sep=\"\\t\")",
                60_000L, false);
        assertFalse(audit.contains("Error"), "fixture load: " + audit);
        String ols = RMEngine.executeAndWaitReturn(
                "ols <- lm(Finished ~ Delay + Quality, data=audit)",
                60_000L, false);
        assertFalse(ols.contains("Error"), "fixture model: " + ols);

        props = new RFlowProperties();
        props.setSummaryParam("ols");
        props.setSummaryResultVar("sm");
        props.setDepend_var(Arrays.asList(new String[] { "Finished" }));
        props.setIndepend_var(
                Arrays.asList(new String[] { "Delay", "Quality" }));
        props.setEqType(REQComponent.TYPE_EQUATION_MR);
        props.setPngFile("target/textwindow-probe-resvsfit.png");
    }

    @Test
    @DisplayName("P-TEXTWIN — statement output lands in the static buffer; icon path non-empty")
    void consoleCaptureReachesStaticBufferAndIconResolves() throws Exception {
        // (a) console capture into TextWindow.info — the writers append, so
        // start from a clean buffer (disposeWindow() would touch Swing state).
        TextWindow.info.clear();
        assertTrue(TextWindow.info.isEmpty(), "static buffer starts empty");

        RSTDExComponent ex = new RSTDExComponent("explanation.std");
        int code = ex.handleCallBack(new StringBuffer(), props);
        assertEquals(RComponent.SUCEESS, code,
                "explanation statement loop must succeed headlessly");
        assertFalse(TextWindow.info.isEmpty(),
                "handleCallBack must append its formatted output to TextWindow.info");

        StringBuilder all = new StringBuilder();
        List<String> entries = TextWindow.info;
        for (int i = 0; i < entries.size(); i++) {
            all.append(entries.get(i)).append('\n');
        }
        String buffer = all.toString();
        assertTrue(buffer.contains("The fitted model has an explanatory power of 5%."),
                "POWER statement display must reach the buffer: " + buffer);
        assertTrue(buffer.contains("Dependent variable Finished is significantly"),
                "SIG statement display must reach the buffer: " + buffer);
        assertTrue(buffer.contains("The dependent variable will be increased by"),
                "COEF statement display must reach the buffer: " + buffer);

        // the loop's PLOT statement opened a png device — flush it like RFlow does
        String devOff = RMEngine.executeAndWaitReturn("dev.off()", 60_000L, false);
        assertFalse(devOff.contains("Error"), "dev.off flush: " + devOff);

        // (b) icon image resource — the TextWindow ctor's png/gif load path,
        // non-empty headlessly (no JFrame is constructed).
        java.net.URL icon = getClass().getClassLoader()
                .getResource(RMAppConst.LOGO_TITLE_IMG);
        assertNotNull(icon,
                "TextWindow icon resource must resolve: " + RMAppConst.LOGO_TITLE_IMG);
        long read = 0;
        try (InputStream in = icon.openStream()) {
            byte[] chunk = new byte[256];
            int n;
            while ((n = in.read(chunk)) > 0) {
                read += n;
            }
        }
        assertTrue(read > 0, "TextWindow icon resource must read non-empty");
        System.out.println("P-TEXTWIN ok: buffer entries=" + entries.size()
                + " icon bytes=" + read);
    }
}
