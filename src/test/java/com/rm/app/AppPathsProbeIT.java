package com.rm.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Probe rows for roadmap #1 (portability): the application root and the flow
 * data locations that resolve against it.
 *
 * <p>These rows are pure Java — no R, no Rserve — so they run in the engine-free
 * build as well as under {@code mvn verify}.
 */
class AppPathsProbeIT {

    @Test
    @DisplayName("P-ROOT — Maven/test code source resolves to a root holding pom.xml")
    void applicationRootResolvesAboveTheClassesDirectory() {
        // Under Maven the code source is target/classes (the previous fix
        // stopped there because the directory was not named app/ or target/).
        File root = new File(RMAppContext.applicationPath);
        assertTrue(new File(root, "pom.xml").isFile(),
                "application root must be the module root under Maven, was " + root);
        assertTrue(new File(root, "demo").isDirectory(),
                "application root must be the directory that holds demo/, was " + root);
        assertTrue(new File(root, "config/log4j.properties").isFile(),
                "application root must hold the shipped logging config, was " + root);
    }

    @Test
    @DisplayName("P-ROOT — findRoot walks up from target/classes to the module root")
    void findRootWalksUpFromTheClassesDirectory(@TempDir Path tmp) throws Exception {
        Path module = Files.createDirectories(tmp.resolve("module"));
        Files.createFile(module.resolve("pom.xml"));
        Files.createDirectories(module.resolve("demo"));
        Path classes = Files.createDirectories(module.resolve("target/classes"));

        assertEquals(module.toFile().getAbsolutePath(),
                RMAppContext.findRoot(classes.toFile(), 4),
                "the walk must find the module root, not target/classes");
    }

    @Test
    @DisplayName("P-ROOT — no marker within reach means no root (CWD fallback)")
    void findRootReturnsNullWithoutMarkers(@TempDir Path tmp) throws Exception {
        Path bare = Files.createDirectories(tmp.resolve("bare/target/classes"));
        assertNull(RMAppContext.findRoot(bare.toFile(), 4),
                "a tree without a root marker must not be claimed as the root");
    }

    @Test
    @DisplayName("P-DATA — relative flow location resolves under the root")
    void relativeLocationResolvesUnderRoot(@TempDir Path tmp) throws Exception {
        Path root = Files.createDirectories(tmp.resolve("app"));
        Path data = Files.createDirectories(root.resolve("demo/data"));
        Path file = Files.createFile(data.resolve("alumni1.txt"));

        assertEquals(file.toFile().getAbsolutePath(),
                AppPaths.resolve(root.toString(), "demo/data/alumni1.txt"),
                "the shipped demos store demo/data/… and must resolve under the root");
    }

    @Test
    @DisplayName("P-DATA — absolute locations pass through untouched")
    void absoluteLocationPassesThrough(@TempDir Path tmp) throws Exception {
        Path file = Files.createFile(tmp.resolve("elsewhere.txt"));
        assertEquals(file.toString(), AppPaths.resolve(tmp.toString(), file.toString()));
        assertEquals("C:\\data\\x.txt", AppPaths.resolve(tmp.toString(), "C:\\data\\x.txt"));
        assertTrue(AppPaths.isAbsolute("/opt/data/x.txt"));
        assertTrue(AppPaths.isAbsolute("//share/data/x.txt"));
    }

    @Test
    @DisplayName("P-DATA — an unresolvable location is returned unchanged")
    void unresolvableLocationPassesThrough(@TempDir Path tmp) throws Exception {
        Files.createDirectories(tmp.resolve("app"));
        assertEquals("demo/data/missing.txt",
                AppPaths.resolve(tmp.resolve("app").toString(), "demo/data/missing.txt"),
                "no guessed path: R must surface the honest error");
    }

    @Test
    @DisplayName("P-DATA — null and blank locations are tolerated")
    void nullAndBlankLocationsAreTolerated() {
        assertNull(AppPaths.resolve("/tmp", null));
        assertEquals("", AppPaths.resolve("/tmp", ""));
        assertEquals("demo/data/alumni1.txt",
                AppPaths.resolve(null, "demo/data/alumni1.txt"),
                "a null root leaves the location untouched rather than guessing");
    }
}
