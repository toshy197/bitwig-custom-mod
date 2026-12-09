package modloader;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.security.CodeSource;
import java.security.ProtectionDomain;
import java.security.cert.Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Standalone multi-mod system class loader for Bitwig Studio.
 *
 * Scans {@code -Dmodloader.dir=<dir>} for {@code *.jar} files, checks
 * {@code mods.properties} in the parent folder (or {@code -Dmodloader.config=...})
 * for {@code <id>=true|false}, loads all enabled mods, and chains their
 * {@link ModTransformer}s as Bitwig classes are defined.
 */
public final class ModClassLoader extends ClassLoader {
    static {
        registerAsParallelCapable();
    }

    private final ClassLoader app;
    private final ClassLoader platform;
    private final List<JarFile> modJars = new ArrayList<>();
    private final List<ModTransformer> transformers = new ArrayList<>();
    private final Map<String, ProtectionDomain> domains = new ConcurrentHashMap<>();

    public ModClassLoader(ClassLoader parent) {
        super(parent);
        this.app = parent;
        this.platform = ClassLoader.getPlatformClassLoader();
        loadMods();
    }

    private void loadMods() {
        String dirPath = System.getProperty("modloader.dir");
        if (dirPath == null || dirPath.isEmpty()) {
            Log.info("ModClassLoader installed (no modloader.dir set)");
            return;
        }
        File modsDir = new File(dirPath);
        if (!modsDir.isDirectory()) {
            Log.info("ModClassLoader: mods dir not found: " + dirPath);
            return;
        }

        Properties enabled = new Properties();
        String cfgPath = System.getProperty("modloader.config");
        File cfgFile = cfgPath != null ? new File(cfgPath) : new File(modsDir.getParentFile(), "mods.properties");
        if (cfgFile.isFile()) {
            try (FileInputStream in = new FileInputStream(cfgFile)) {
                enabled.load(in);
            } catch (IOException e) {
                Log.error("Failed reading " + cfgFile, e);
            }
        }

        File[] files = modsDir.listFiles((d, n) -> n.endsWith(".jar"));
        if (files == null || files.length == 0) {
            Log.info("ModClassLoader: no mod jars in " + dirPath);
            return;
        }
        Arrays.sort(files);

        List<String> transformerNames = new ArrayList<>();
        List<String> loadedIds = new ArrayList<>();

        for (File f : files) {
            try {
                JarFile jf = new JarFile(f);
                Properties meta = new Properties();
                JarEntry me = jf.getJarEntry("META-INF/mod.properties");
                if (me != null) {
                    try (InputStream in = jf.getInputStream(me)) {
                        meta.load(in);
                    }
                }
                String id = meta.getProperty("id", f.getName().replaceAll("\\.jar$", ""));
                boolean isEnabled = Boolean.parseBoolean(enabled.getProperty(id, "true"));
                if (!isEnabled) {
                    jf.close();
                    Log.info("Skipping disabled mod: " + id);
                    continue;
                }
                modJars.add(jf);
                loadedIds.add(id);
                String tClass = meta.getProperty("transformer");
                if (tClass != null && !tClass.isBlank()) {
                    transformerNames.add(tClass.trim());
                }
            } catch (Throwable t) {
                Log.error("Failed opening mod jar " + f.getName(), t);
            }
        }

        for (String tName : transformerNames) {
            try {
                Class<?> c = defineFromMods(tName);
                if (c != null) {
                    Object inst = c.getDeclaredConstructor().newInstance();
                    if (inst instanceof ModTransformer mt) {
                        transformers.add(mt);
                    }
                }
            } catch (Throwable t) {
                Log.error("Failed instantiating transformer " + tName, t);
            }
        }

        Log.info("ModClassLoader ready: enabled=" + loadedIds + ", transformers=" + transformers.size());
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            Class<?> c = findLoadedClass(name);
            if (c == null) {
                try {
                    c = platform.loadClass(name);
                } catch (ClassNotFoundException ignored) {
                }
            }
            if (c == null) c = defineFromMods(name);
            if (c == null) c = defineFromClasspath(name);
            if (c == null) c = app.loadClass(name);
            if (resolve) resolveClass(c);
            return c;
        }
    }

    private Class<?> defineFromMods(String name) {
        String entryName = name.replace('.', '/') + ".class";
        for (JarFile jf : modJars) {
            JarEntry entry = jf.getJarEntry(entryName);
            if (entry != null) {
                try (InputStream in = jf.getInputStream(entry)) {
                    byte[] b = in.readAllBytes();
                    return defineClass(name, b, 0, b.length, domainFor(new URL("file:" + jf.getName()), null));
                } catch (IOException e) {
                    Log.error("Failed reading mod class " + name, e);
                    return null;
                }
            }
        }
        return null;
    }

    private Class<?> defineFromClasspath(String name) {
        String path = name.replace('.', '/') + ".class";
        URL url = app.getResource(path);
        if (url == null) return null;
        byte[] bytes;
        URL location = null;
        try {
            URLConnection con = url.openConnection();
            if (con instanceof JarURLConnection jc) {
                location = jc.getJarFileURL();
            }
            try (InputStream in = con.getInputStream()) {
                bytes = readAll(in);
            }
        } catch (IOException e) {
            Log.error("Failed reading " + url, e);
            return null;
        }
        if (location == null) location = url;
        for (ModTransformer mt : transformers) {
            try {
                byte[] patched = mt.transform(name, bytes);
                if (patched != null) bytes = patched;
            } catch (Throwable t) {
                Log.error("Transformer " + mt.getClass().getName() + " failed on " + name, t);
            }
        }
        return defineClass(name, bytes, 0, bytes.length, domainFor(location, null));
    }

    private ProtectionDomain domainFor(URL location, Certificate[] certs) {
        return domains.computeIfAbsent(location.toString(),
                k -> new ProtectionDomain(new CodeSource(location, certs), null, this, null));
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        in.transferTo(out);
        return out.toByteArray();
    }

    @SuppressWarnings("unused")
    void appendToClassPathForInstrumentation(String path) {
    }
}
