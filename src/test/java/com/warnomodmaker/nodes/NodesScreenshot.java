package com.warnomodmaker.nodes;

import com.warnomodmaker.gui.nodes.NodesPanel;
import com.warnomodmaker.gui.theme.WarnoTheme;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

/** Renders the Nodes workspace off screen to PNG files, to check the layout. Arguments: output folder. */
public final class NodesScreenshot {
    public static void main(String[] args) throws Exception {
        Path out = Path.of(args[0]);
        Files.createDirectories(out);
        WarnoTheme.setup();
        for (String example : new String[]{"Abandon broken attacks", "More attacks"}) {
            Path graphs = Files.createTempDirectory("shot");
            GraphStore store = new GraphStore(graphs);
            NodeGraph graph = GraphTemplates.all().get(example).get();
            store.save(store.fileFor(graph.name), graph);
            SwingUtilities.invokeAndWait(() -> {
                NodesPanel panel = new NodesPanel(store);
                JFrame frame = new JFrame();
                frame.setUndecorated(true);
                frame.setContentPane(panel);
                frame.setSize(1600, 900);
                frame.addNotify();
                frame.validate();
                panel.activate();
                frame.validate();
                BufferedImage image = new BufferedImage(1600, 900, BufferedImage.TYPE_INT_RGB);
                // fit the graph to the canvas now that it has a size, then paint
                for (int pass = 0; pass < 2; pass++) {
                    fit(panel);
                    Graphics2D g = image.createGraphics();
                    frame.getContentPane().paint(g);
                    g.dispose();
                }
                try {
                    ImageIO.write(image, "png", out.resolve(example.replace(' ', '-') + ".png").toFile());
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
                frame.dispose();
            });
        }
        System.exit(0);
    }

    private static void fit(Container container) {
        for (Component child : container.getComponents()) {
            if (child instanceof com.warnomodmaker.gui.nodes.GraphCanvas canvas) canvas.frameAll();
            else if (child instanceof Container inner) fit(inner);
        }
    }
}
