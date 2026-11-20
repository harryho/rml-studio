package com.rm.app.r;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.log4j.PropertyConfigurator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.rm.app.RMAppContext;
import com.rm.app.log.SystemLogger;

/**
 * P-LOG — plan T6 (K-12, rev-4 M2-corrected), 1 method so
 * {@code -Dtest=LogProbeIT} reports {@code Tests run: 1, Failures: 0}.
 *
 * <p>Proves the reload4j drop-in works end-to-end: the probe writes a
 * temporary {@code log4j.properties} (File appender into the probe's own temp
 * dir outside the repo), {@code PropertyConfigurator.configure(<temp>)}, logs
 * one line through the app's own {@code SystemLogger.fileLogger} and asserts
 * the line landed in that file.
 *
 * <p>It also records the product state honestly: the repo ships NO
 * {@code log4j.properties} (M2), so {@code SystemLogger}'s static
 * {@code configure(applicationPath + "/log4j.properties")} initialises
 * reload4j with no appenders and produces no log file — asserted here as the
 * config file's absence. No {@code LogManager.shutdown()} is called (suite
 * isolation: each probe suite runs in its own JVM, but the product's static
 * configuration is deliberately left untouched).
 */
@DisplayName("Log probe — plan P-LOG (K-12, reload4j end-to-end)")
class LogProbeIT {

    @Test
    @DisplayName("P-LOG — SystemLogger line lands in the temp File appender")
    void systemLoggerWritesConfiguredFileAppender() throws Exception {
        if (RMAppContext.applicationPath == null) {
            RMAppContext.applicationPath =
                    new File(".").getCanonicalPath().replaceAll("\\\\", "/");
        }

        // Product state (M2): no config ships anywhere in the tree.
        assertFalse(new File(RMAppContext.applicationPath, "log4j.properties").exists(),
                "no log4j.properties may ship at applicationPath (M2 producer story)");

        // Trigger the product's static init first: it configures the absent
        // file (no appenders — the app's own state), then exposes fileLogger.
        assertNotNull(SystemLogger.fileLogger,
                "SystemLogger must expose its logger after static init");

        // Temporary config — File appender into the probe's own temp dir.
        Path dir = Files.createTempDirectory("rml-logprobe");
        Path props = dir.resolve("log4j.properties");
        Path log = dir.resolve("probe.log");
        Files.writeString(props,
                "log4j.rootLogger=INFO, PROBE\n"
                        + "log4j.appender.PROBE=org.apache.log4j.FileAppender\n"
                        + "log4j.appender.PROBE.File=" + log.toAbsolutePath() + "\n"
                        + "log4j.appender.PROBE.layout=org.apache.log4j.PatternLayout\n"
                        + "log4j.appender.PROBE.layout.ConversionPattern=%m%n\n");
        PropertyConfigurator.configure(props.toAbsolutePath().toString());

        String marker = "P-LOG reload4j round-trip marker "
                + System.nanoTime();
        SystemLogger.fileLogger.info(marker);

        assertTrue(Files.exists(log), "configured File appender must create the log");
        String content = Files.readString(log);
        assertTrue(content.contains(marker),
                "logged line must land in the appender file, got: " + content);
        System.out.println("P-LOG ok: marker landed in " + log);
    }
}
