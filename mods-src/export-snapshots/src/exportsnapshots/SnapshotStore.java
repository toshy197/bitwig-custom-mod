package exportsnapshots;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Stores export snapshots for a single Bitwig project as JSON files inside:
 *   <project-folder>/export-snapshots/<name>.json
 */
final class SnapshotStore {
    static final String FOLDER_NAME = "export-snapshots";
    static final String EXT = ".json";

    final File dir;

    SnapshotStore(File projectFolder) {
        this.dir = new File(projectFolder, FOLDER_NAME);
    }

    List<String> names() {
        List<String> out = new ArrayList<>();
        File[] files = dir.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(EXT) && !n.startsWith("."));
        if (files == null) return out;
        for (File f : files) {
            out.add(f.getName().substring(0, f.getName().length() - EXT.length()));
        }
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    boolean exists(String name) {
        return fileFor(name).isFile();
    }

    File fileFor(String name) {
        return new File(dir, cleanName(name) + EXT);
    }

    @SuppressWarnings("unchecked")
    Map<String, Object> read(String name) throws IOException {
        String text = Files.readString(fileFor(name).toPath(), StandardCharsets.UTF_8);
        Object parsed = JsonCodec.parse(text);
        if (!(parsed instanceof Map<?, ?>)) {
            throw new IOException("Invalid snapshot file: " + fileFor(name));
        }
        return (Map<String, Object>) parsed;
    }

    File write(String name, Map<String, Object> state) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("Could not create directory " + dir);
        }
        File target = fileFor(name);
        File tmp = new File(dir, "." + target.getName() + ".tmp");
        Files.writeString(tmp.toPath(), JsonCodec.write(state), StandardCharsets.UTF_8);
        try {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        return target;
    }

    boolean delete(String name) {
        return fileFor(name).delete();
    }

    static String cleanName(String raw) {
        String s = raw == null ? "" : raw.strip();
        s = s.replaceAll("[/\\\\:*?\"<>|\\p{Cntrl}]", "-");
        while (s.startsWith(".")) s = s.substring(1);
        s = s.strip();
        if (s.length() > 120) s = s.substring(0, 120).strip();
        return s;
    }

    String nextAvailableName() {
        List<String> existing = names();
        for (int i = 1; i < 10000; i++) {
            String candidate = "Snapshot " + i;
            boolean taken = false;
            for (String n : existing) {
                if (n.equalsIgnoreCase(candidate)) {
                    taken = true;
                    break;
                }
            }
            if (!taken) return candidate;
        }
        return "Snapshot";
    }
}
