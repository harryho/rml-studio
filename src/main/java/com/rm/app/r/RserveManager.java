package com.rm.app.r;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import org.rosuda.REngine.Rserve.RConnection;

/** Rserve lifecycle (out-of-process bridge — human direction gate, 2026-11-15). */
public final class RserveManager {
    private static RserveManager instance;
    private Process proc;
    private int port = 6311;
    private RConnection conn;

    public static synchronized RserveManager get() {
        if (instance == null) instance = new RserveManager();
        return instance;
    }

    /** Locate Rserve binary by scanning .libPaths(), launch with R_HOME, TCP health-check, connect. */
    public synchronized RConnection start() throws Exception {
        if (conn != null) return conn;
        String rHome = com.rm.app.reg.RDetecter.detectRHome();   // env R_HOME -> R RHOME -> reg query
        // writeLines() carries NO double quotes: the Windows Rscript front-end strips
        // them from -e expressions (live observation 2026-11-16 — cat(sep=":") arrived
        // as a syntax error); join to the ':'-separated form findRserveBin expects.
        String libs = evalRscript(rHome, "writeLines(.libPaths())")
                .trim().replace("\r\n", ":").replace("\n", ":");
        File bin = findRserveBin(libs);                           // <lib>/Rserve/libs/Rserve
        port = freePort();
        ProcessBuilder pb = new ProcessBuilder(bin.getAbsolutePath(),
                "--RS-port", String.valueOf(port), "--no-save", "--RS-no-daemon");
        pb.environment().put("R_HOME", rHome);
        // Windows: Rserve.exe loads R.dll from <rHome>/bin/x64 — without that dir on the
        // child's PATH the process dies at load time ("R.dll was not found") and the port
        // never opens (live observation 2026-11-16, scoop R 4.6.2; disclosed for P6).
        java.io.File x64bin = new java.io.File(rHome, "bin/x64");
        java.io.File rbin = new java.io.File(rHome, "bin");
        String prepend = (x64bin.isDirectory() ? x64bin.getPath() + ";" : "")
                + rbin.getPath() + ";";
        pb.environment().put("PATH",
                prepend + pb.environment().getOrDefault("PATH", ""));
        pb.redirectErrorStream(true);
        // child stdio -> a file, never a pipe: an undrained pipe faults/blocks Rserve, and
        // inheritIO() steals surefire's stdout pipe so Maven never sees EOF (verified 2026-11-16)
        pb.redirectOutput(ProcessBuilder.Redirect.to(new File(
                System.getProperty("java.io.tmpdir"), "rserve-" + port + ".log")));
        proc = pb.start();
        waitHealthy(port, 30_000);
        conn = new RConnection("127.0.0.1", port);
        return conn;
    }

    public synchronized void shutdown() {
        try { if (conn != null) conn.shutdown(); } catch (Exception ignored) { }
        if (proc != null) proc.destroy();
        conn = null; proc = null;
    }

    /** @return the live connection, or the port this manager started Rserve on. */
    public synchronized int getPort() { return port; }

    /** @return this manager's RConnection (null until start()). */
    public synchronized RConnection getConnection() { return conn; }

    /** TCP poll every 200 ms until timeout. */
    private static void waitHealthy(int port, long ms) throws Exception {
        long deadline = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < deadline) {
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress("127.0.0.1", port), 200);
                return;
            } catch (Exception e) {
                Thread.sleep(200);
            }
        }
        throw new IllegalStateException("Rserve did not become healthy on port " + port);
    }

    /** scan "<lib>/Rserve/libs/Rserve" for each .libPaths() entry (incl. R_LIBS_USER — the setup
     *  script installs there); return first existing. The list is ':'-joined (plan Appendix B);
     *  a colon at index 1 is a Windows drive letter, every other one is a separator.
     *  Layouts probed: Linux/macOS "libs/Rserve[.exe]" AND Windows R 4.2+ "libs/x64/Rserve.exe"
     *  (live observation: scoop R 4.6.2 site-library installs only the x64 layout —
     *  lead, 2026-11-16; Appendix B synced, disclosed for P6). */
    private static File findRserveBin(String libPaths) {
        if (libPaths != null) {
            String s = File.separator;
            String[] rels = {
                "Rserve" + s + "libs" + s + "Rserve",
                "Rserve" + s + "libs" + s + "Rserve.exe",
                "Rserve" + s + "libs" + s + "x64" + s + "Rserve",
                "Rserve" + s + "libs" + s + "x64" + s + "Rserve.exe" };
            int start = 0;
            for (int i = 0; i <= libPaths.length(); i++) {
                if (i < libPaths.length() && !(libPaths.charAt(i) == ':' && i != 1)) continue;
                String lib = libPaths.substring(start, i).trim();
                start = i + 1;
                if (lib.length() == 0) continue;
                for (int j = 0; j < rels.length; j++) {
                    File f = new File(lib, rels[j]);
                    if (f.isFile()) return f;
                }
            }
        }
        throw new IllegalStateException("Rserve binary not found in .libPaths(): " + libPaths);
    }

    private static int freePort() throws java.io.IOException { try (Socket s = new Socket()) { s.bind(new InetSocketAddress("127.0.0.1", 0)); return s.getLocalPort(); } }

    /** run <rHome>/bin/Rscript -e expr, capture stdout. Candidates include bin/x64/ —
     *  Windows R 4.2+ installs Rscript under bin/x64/ (live observation: scoop R 4.6.2 —
     *  lead, 2026-11-16; Appendix B synced, disclosed for P6). */
    private static String evalRscript(String rHome, String expr) {
        if (rHome == null || rHome.length() == 0) return "";
        String[] candidates = { rHome + "/bin/Rscript", rHome + "/bin/Rscript.exe",
                rHome + "/bin/x64/Rscript", rHome + "/bin/x64/Rscript.exe" };
        for (int i = 0; i < candidates.length; i++) {
            File f = new File(candidates[i]);
            if (!f.isFile()) continue;
            try {
                ProcessBuilder pb = new ProcessBuilder(f.getAbsolutePath(), "-e", expr);
                pb.redirectErrorStream(true);
                Process p = pb.start();
                BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = r.readLine()) != null) sb.append(line).append('\n');
                r.close();
                p.waitFor();
                return sb.toString().trim();
            } catch (Exception e) {
                // try the next candidate
            }
        }
        return "";
    }
}
