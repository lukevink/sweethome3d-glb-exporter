package com.lvink.sweethome3d.glb;

import com.eteks.sweethome3d.model.HomeTexture;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

class TextureImageReader {
  static byte[] readPng(File file) throws IOException {
    return readPng(file, ExportOptions.DEFAULT);
  }

  static byte[] readPng(File file, ExportOptions options) throws IOException {
    if (file == null || !file.isFile()) {
      return null;
    }
    BufferedImage image = ImageIO.read(file);
    if (image == null) {
      return null;
    }
    return writePng(optimizeImage(image, options));
  }

  static byte[] readPng(HomeTexture texture) throws IOException {
    return readPng(texture, ExportOptions.DEFAULT);
  }

  static byte[] readPng(HomeTexture texture, ExportOptions options) throws IOException {
    if (texture == null || texture.getImage() == null) {
      return null;
    }

    InputStream in = texture.getImage().openStream();
    try {
      BufferedImage image = ImageIO.read(in);
      if (image == null) {
        return null;
      }
      return writePng(optimizeImage(image, options));
    } finally {
      in.close();
    }
  }

  private static BufferedImage optimizeImage(BufferedImage image, ExportOptions options) {
    int maxSize = options != null ? options.maxTextureSize() : 0;
    if (maxSize <= 0 || (image.getWidth() <= maxSize && image.getHeight() <= maxSize)) {
      return image;
    }

    float scale = Math.min((float) maxSize / image.getWidth(), (float) maxSize / image.getHeight());
    int width = Math.max(1, Math.round(image.getWidth() * scale));
    int height = Math.max(1, Math.round(image.getHeight() * scale));
    int type = image.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
    BufferedImage resized = new BufferedImage(width, height, type);
    Graphics2D graphics = resized.createGraphics();
    try {
      graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      graphics.drawImage(image, 0, 0, width, height, null);
    } finally {
      graphics.dispose();
    }
    return resized;
  }

  private static byte[] writePng(BufferedImage image) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, "png", out);
    return out.toByteArray();
  }
}
