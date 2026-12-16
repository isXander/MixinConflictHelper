package dev.isxander.mixinconflicthelper.test;

import dev.isxander.mixinconflicthelper.gui.SwingPopups;
import dev.isxander.mixinconflicthelper.utils.Mod;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.io.File;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

public class PopupTest {
    private static JButton button(Container container, String text) {
        for (Component component : container.getComponents()) {
            if (component instanceof JButton b && text.equals(b.getText())) return b;
            if (component instanceof Container child) {
                JButton result = button(child, text);
                if (result != null) return result;
            }
        }
        return null;
    }

    public static void main(String[] args) throws Exception {
        var failure = new AtomicReference<Throwable>();
        var screenshot = new File(args[0]);
        screenshot.getParentFile().mkdirs();
        SwingUtilities.invokeAndWait(() -> {
            var timer = new Timer(500, null);
            int[] stage = {0};
            timer.addActionListener(event -> {
                try {
                    for (Window window : Window.getWindows()) {
                        if (!(window instanceof JDialog dialog) || !dialog.isShowing()) continue;
                        if (!"Mixin Conflict Helper".equals(dialog.getTitle())) continue;
                        JButton copy = button(dialog, "Copy issue template");
                        if (copy == null || button(dialog, "Injector Fixture") == null
                                || button(dialog, "Overwriter Fixture") == null) {
                            throw new AssertionError("Missing conflict or copy buttons");
                        }
                        if (stage[0] == 0) {
                            var image = new java.awt.image.BufferedImage(dialog.getWidth(), dialog.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
                            var graphics = image.createGraphics();
                            dialog.printAll(graphics);
                            graphics.dispose();
                            ImageIO.write(image, "png", screenshot);
                            stage[0] = 1;
                            copy.doClick();
                            return;
                        }
                        Object clipboard = Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
                        if (!"Conflict issue template test".equals(clipboard)) {
                            throw new AssertionError("Copy issue template did not copy the report");
                        }
                        stage[0] = 2;
                        timer.stop();
                        for (Window open : Window.getWindows()) open.dispose();
                        return;
                    }
                } catch (Throwable th) {
                    failure.set(th);
                    timer.stop();
                    for (Window window : Window.getWindows()) window.dispose();
                }
            });
            timer.start();
            try {
                SwingPopups.conflict(
                        new Mod("mch-test-injector", "Injector Fixture", List.of(), Optional.of("https://example.invalid/issues"), Optional.empty()),
                        new Mod("mch-test-overwriter", "Overwriter Fixture", List.of(), Optional.of("https://example.invalid/issues"), Optional.empty()),
                        "Conflict issue template test");
                if (stage[0] != 2 && failure.get() == null) failure.set(new AssertionError("Popup closed before checks completed"));
            } catch (Throwable th) {
                failure.set(th);
            } finally {
                timer.stop();
            }
        });
        if (failure.get() != null) throw new AssertionError("Popup checks failed", failure.get());
        System.out.println("Popup assertions passed: both culprit buttons, copy button, clipboard, close");
    }
}
