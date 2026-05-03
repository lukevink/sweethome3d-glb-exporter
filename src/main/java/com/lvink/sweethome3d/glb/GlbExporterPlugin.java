package com.lvink.sweethome3d.glb;

import com.eteks.sweethome3d.plugin.Plugin;
import com.eteks.sweethome3d.plugin.PluginAction;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FileDialog;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.KeyboardFocusManager;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.BasicStroke;
import java.awt.Window;
import java.io.File;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JCheckBox;
import javax.swing.Icon;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JRadioButton;
import javax.swing.SwingWorker;

public class GlbExporterPlugin extends Plugin {
  @Override
  public PluginAction[] getActions() {
    return new PluginAction[] {new ExportGlbAction()};
  }

  private class ExportGlbAction extends PluginAction {
    ExportGlbAction() {
      putPropertyValue(Property.NAME, "Export to GLB / glTF...");
      putPropertyValue(Property.MENU, "3D view");
      putPropertyValue(Property.SHORT_DESCRIPTION, "Export the home as a named GLB or split glTF scene");
      setEnabled(true);
    }

    @Override
    public void execute() {
      final ExportRequest request = chooseExportRequest();
      if (request == null) {
        return;
      }
      final File output = request.output;

      final JDialog progressDialog = createProgressDialog();
      setEnabled(false);
      SwingWorker<Void, Void> worker = new SwingWorker<Void, Void>() {
        @Override
        protected Void doInBackground() throws Exception {
          new HomeGlbExporter(getHome(), request.options).export(output);
          return null;
        }

        @Override
        protected void done() {
          progressDialog.dispose();
          setEnabled(true);
          try {
            get();
            JOptionPane.showMessageDialog(null,
                "Exported GLB:\n" + output.getAbsolutePath(),
                "GLB Exporter",
                JOptionPane.INFORMATION_MESSAGE,
                new CheckIcon());
          } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            showExportError(ex);
          } catch (ExecutionException ex) {
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            showExportError(cause);
          }
        }
      };
      worker.execute();
      progressDialog.setVisible(true);
    }

    private ExportRequest chooseExportRequest() {
      ExportOptions options = chooseExportOptions();
      if (options == null) {
        return null;
      }

      Frame owner = getOwnerFrame();
      FileDialog dialog = new FileDialog(owner, options.isSeparateGltf() ? "Export to glTF" : "Export to GLB", FileDialog.SAVE);
      dialog.setFile(defaultFileName(options.fileExtension()));
      dialog.setVisible(true);

      String file = dialog.getFile();
      String directory = dialog.getDirectory();
      if (file == null || directory == null) {
        return null;
      }
      File output = ensureExtension(new File(directory, file), options.fileExtension());
      return new ExportRequest(output, options);
    }

    private ExportOptions chooseExportOptions() {
      JCheckBox optimize = new JCheckBox("Optimize size and performance");
      optimize.setToolTipText("Resize embedded textures to 512 x 512 and write importer-friendly compact data.");
      JCheckBox customWalls = new JCheckBox("Use custom wall exporter");
      customWalls.setToolTipText("Use the experimental grouped wall block exporter. Leave unchecked to use Sweet Home 3D wall geometry with door/window cutouts.");

      JRadioButton glb = new JRadioButton("GLB, everything contained", true);
      JRadioButton gltf = new JRadioButton("glTF, split into .gltf, .bin, and textures");
      ButtonGroup formatGroup = new ButtonGroup();
      formatGroup.add(glb);
      formatGroup.add(gltf);

      JPanel formatPanel = new JPanel(new GridLayout(0, 1));
      formatPanel.add(glb);
      formatPanel.add(gltf);

      JPanel checkPanel = new JPanel(new GridLayout(0, 1));
      checkPanel.add(optimize);
      checkPanel.add(customWalls);

      JPanel panel = new JPanel(new BorderLayout(0, 8));
      panel.add(new JLabel("Export options"), BorderLayout.NORTH);
      panel.add(formatPanel, BorderLayout.CENTER);
      panel.add(checkPanel, BorderLayout.SOUTH);
      int result = JOptionPane.showConfirmDialog(getOwnerFrame(),
          panel,
          "GLB Exporter",
          JOptionPane.OK_CANCEL_OPTION,
          JOptionPane.PLAIN_MESSAGE);
      if (result != JOptionPane.OK_OPTION) {
        return null;
      }
      return new ExportOptions(
          optimize.isSelected(),
          customWalls.isSelected(),
          gltf.isSelected() ? ExportOptions.OutputFormat.GLTF_SEPARATE : ExportOptions.OutputFormat.GLB);
    }

    private JDialog createProgressDialog() {
      final JDialog dialog = new JDialog(getOwnerFrame(), "Exporting GLB", true);
      JPanel panel = new JPanel(new BorderLayout(0, 10));
      panel.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
      panel.add(new JLabel("Exporting GLB..."), BorderLayout.NORTH);

      JProgressBar progressBar = new JProgressBar();
      progressBar.setIndeterminate(true);
      panel.add(progressBar, BorderLayout.CENTER);

      dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
      dialog.setContentPane(panel);
      dialog.pack();
      dialog.setLocationRelativeTo(getOwnerFrame());
      return dialog;
    }

    private void showExportError(Throwable ex) {
      ex.printStackTrace();
      JOptionPane.showMessageDialog(null,
          "GLB export failed:\n" + ex.getMessage(),
          "GLB Exporter",
          JOptionPane.ERROR_MESSAGE);
    }

    private Frame getOwnerFrame() {
      Window window = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
      if (window instanceof Frame) {
        return (Frame) window;
      }
      return JOptionPane.getRootFrame();
    }

    private String defaultFileName(String extension) {
      String homeName = getHome().getName();
      if (homeName == null || homeName.trim().length() == 0) {
        homeName = "SweetHome3D";
      }
      homeName = homeName.trim().replace('\\', '/');
      int slashIndex = homeName.lastIndexOf('/');
      if (slashIndex >= 0) {
        homeName = homeName.substring(slashIndex + 1);
      }
      if (homeName.toLowerCase().endsWith(".sh3d")) {
        homeName = homeName.substring(0, homeName.length() - ".sh3d".length());
      }
      return homeName.replaceAll("[\\\\/:*?\"<>|]+", "_") + extension;
    }

    private File ensureExtension(File file, String extension) {
      String path = file.getAbsolutePath();
      if (path.toLowerCase().endsWith(extension)) {
        return file;
      }
      if (path.toLowerCase().endsWith(".glb") || path.toLowerCase().endsWith(".gltf")) {
        path = path.substring(0, path.lastIndexOf('.'));
      }
      return new File(path + extension);
    }
  }

  private static class ExportRequest {
    final File output;
    final ExportOptions options;

    ExportRequest(File output, ExportOptions options) {
      this.output = output;
      this.options = options;
    }
  }

  private static class CheckIcon implements Icon {
    public int getIconWidth() {
      return 32;
    }

    public int getIconHeight() {
      return 32;
    }

    public void paintIcon(Component component, Graphics graphics, int x, int y) {
      Graphics2D g = (Graphics2D) graphics.create();
      try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(45, 166, 84));
        g.fillOval(x, y, 32, 32);
        g.setColor(Color.WHITE);
        Stroke oldStroke = g.getStroke();
        g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(x + 9, y + 17, x + 14, y + 22);
        g.drawLine(x + 14, y + 22, x + 24, y + 10);
        g.setStroke(oldStroke);
      } finally {
        g.dispose();
      }
    }
  }
}
