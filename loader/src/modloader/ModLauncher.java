package modloader;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Tiny dark-themed checkbox launcher for toggling Bitwig mods on/off
 * before starting Bitwig Studio.
 */
public final class ModLauncher {
    private static final Color BG = new Color(30, 32, 36);
    private static final Color CARD = new Color(40, 43, 48);
    private static final Color FG = new Color(230, 232, 236);
    private static final Color MUTED = new Color(155, 160, 170);
    private static final Color ACCENT = new Color(255, 130, 45);

    private record ModEntry(String id, String name, String description, File jarFile, JCheckBox box) {}

    public static void main(String[] args) {
        if (args.length < 2) {
            System.err.println("Usage: ModLauncher <workspaceDir> <bitwigExe>");
            System.exit(1);
        }
        File workspace = new File(args[0]);
        File bitwigExe = new File(args[1]);
        SwingUtilities.invokeLater(() -> showUi(workspace, bitwigExe));
    }

    private static void showUi(File workspace, File bitwigExe) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }

        File modsSrcDir = new File(workspace, "mods");
        File runtimeDir = new File(System.getenv("LOCALAPPDATA"), "BitwigMods");
        File cfgFile = new File(runtimeDir, "mods.properties");
        runtimeDir.mkdirs();

        Properties saved = new Properties();
        if (cfgFile.isFile()) {
            try (FileInputStream in = new FileInputStream(cfgFile)) {
                saved.load(in);
            } catch (IOException ignored) {
            }
        }

        List<ModEntry> entries = new ArrayList<>();
        File[] jars = modsSrcDir.listFiles((d, n) -> n.endsWith(".jar"));
        if (jars != null) {
            Arrays.sort(jars);
            for (File jar : jars) {
                Properties meta = new Properties();
                try (JarFile jf = new JarFile(jar)) {
                    JarEntry me = jf.getJarEntry("META-INF/mod.properties");
                    if (me != null) {
                        try (InputStream in = jf.getInputStream(me)) {
                            meta.load(in);
                        }
                    }
                } catch (IOException ignored) {
                }
                String id = meta.getProperty("id", jar.getName().replaceAll("\\.jar$", ""));
                String name = meta.getProperty("name", id);
                String desc = meta.getProperty("description", jar.getName());
                boolean enabled = Boolean.parseBoolean(saved.getProperty(id, "true"));
                JCheckBox cb = new JCheckBox(name, enabled);
                cb.setBackground(CARD);
                cb.setForeground(FG);
                cb.setFocusPainted(false);
                cb.setFont(cb.getFont().deriveFont(Font.BOLD, 13f));
                entries.add(new ModEntry(id, name, desc, jar, cb));
            }
        }

        JFrame frame = new JFrame("Bitwig Mod Launcher");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.getContentPane().setBackground(BG);
        frame.setLayout(new BorderLayout(10, 10));

        JLabel title = new JLabel("Bitwig Studio Mods");
        title.setForeground(FG);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));
        title.setBorder(BorderFactory.createEmptyBorder(14, 16, 4, 16));
        frame.add(title, BorderLayout.NORTH);

        JPanel listPanel = new JPanel();
        listPanel.setLayout(new BoxLayout(listPanel, BoxLayout.Y_AXIS));
        listPanel.setBackground(BG);
        listPanel.setBorder(BorderFactory.createEmptyBorder(4, 14, 4, 14));

        if (entries.isEmpty()) {
            JLabel empty = new JLabel("No mod JARs found in " + modsSrcDir.getPath());
            empty.setForeground(MUTED);
            listPanel.add(empty);
        } else {
            for (ModEntry e : entries) {
                JPanel card = new JPanel(new GridLayout(2, 1, 2, 2));
                card.setBackground(CARD);
                card.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
                card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 60));
                card.add(e.box());
                JLabel d = new JLabel("   " + e.description());
                d.setForeground(MUTED);
                d.setFont(d.getFont().deriveFont(11.5f));
                card.add(d);
                listPanel.add(card);
                listPanel.add(Box.createVerticalStrut(6));
            }
        }

        JScrollPane scroll = new JScrollPane(listPanel);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(BG);
        frame.add(scroll, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(8, 0));
        footer.setBackground(BG);
        footer.setBorder(BorderFactory.createEmptyBorder(6, 14, 14, 14));

        JButton launchPlain = new JButton("Launch Vanilla");
        launchPlain.addActionListener(ev -> {
            launchBitwig(bitwigExe, null, null, null);
            frame.dispose();
        });

        JButton launchMods = new JButton("Launch Bitwig");
        launchMods.setBackground(ACCENT);
        launchMods.setForeground(Color.BLACK);
        launchMods.setFont(launchMods.getFont().deriveFont(Font.BOLD, 13f));
        launchMods.addActionListener(ev -> {
            try {
                Properties out = new Properties();
                File runtimeMods = new File(runtimeDir, "mods");
                runtimeMods.mkdirs();
                // Clean old jars in runtimeMods
                File[] old = runtimeMods.listFiles((d, n) -> n.endsWith(".jar"));
                if (old != null) for (File o : old) o.delete();

                for (ModEntry e : entries) {
                    out.setProperty(e.id(), Boolean.toString(e.box().isSelected()));
                    if (e.box().isSelected()) {
                        Files.copy(e.jarFile().toPath(), new File(runtimeMods, e.jarFile().getName()).toPath(),
                                StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                try (FileOutputStream fos = new FileOutputStream(cfgFile)) {
                    out.store(fos, "Bitwig Mod Launcher configuration");
                }

                File bootSrc = new File(workspace, "build/modloader.jar");
                File bootDst = new File(runtimeDir, "modloader.jar");
                Files.copy(bootSrc.toPath(), bootDst.toPath(), StandardCopyOption.REPLACE_EXISTING);

                launchBitwig(bitwigExe, bootDst, runtimeMods, cfgFile);
                frame.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(frame, "Failed to launch: " + ex.getMessage(),
                        "Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        footer.add(launchPlain, BorderLayout.WEST);
        footer.add(launchMods, BorderLayout.EAST);
        frame.add(footer, BorderLayout.SOUTH);

        frame.setSize(440, 320);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    private static void launchBitwig(File bitwigExe, File bootJar, File runtimeMods, File cfgFile) {
        try {
            ProcessBuilder pb = new ProcessBuilder(bitwigExe.getAbsolutePath());
            pb.directory(bitwigExe.getParentFile());
            if (bootJar != null) {
                String opts = "-Xbootclasspath/a:" + bootJar.getAbsolutePath()
                        + " -Djava.system.class.loader=modloader.ModClassLoader"
                        + " -Dmodloader.dir=" + runtimeMods.getAbsolutePath()
                        + " -Dmodloader.config=" + cfgFile.getAbsolutePath();
                pb.environment().put("JAVA_TOOL_OPTIONS", opts);
            } else {
                pb.environment().remove("JAVA_TOOL_OPTIONS");
            }
            pb.start();
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(null, "Could not start Bitwig: " + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }
}
