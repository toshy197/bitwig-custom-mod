package modloader;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;

/** Simple file logger safe to call during early JVM / classloader startup. */
public final class Log {
    private static final String FILE;

    static {
        String f = System.getProperty("modloader.log");
        if (f == null) {
            String base = System.getenv("LOCALAPPDATA");
            if (base == null) base = System.getProperty("java.io.tmpdir");
            File dir = new File(base, "BitwigMods");
            dir.mkdirs();
            f = new File(dir, "modloader.log").getPath();
        }
        FILE = f;
    }

    private Log() {
    }

    public static synchronized void info(String msg) {
        write("INFO  " + msg);
    }

    public static synchronized void error(String msg, Throwable t) {
        StringWriter sw = new StringWriter();
        if (t != null) t.printStackTrace(new PrintWriter(sw));
        write("ERROR " + msg + (t != null ? "\n" + sw : ""));
    }

    private static void write(String line) {
        try (FileWriter w = new FileWriter(FILE, true)) {
            w.write(System.currentTimeMillis() + " " + line + "\n");
        } catch (Exception ignored) {
        }
    }
}
