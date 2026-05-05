package com.lvink.sweethome3d.glb;

import com.eteks.sweethome3d.model.HomeTexture;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

class TextureImageReader {
  static TextureImage readTexture(File file) throws IOException {
    return readTexture(file, ExportOptions.DEFAULT);
  }

  static TextureImage readTexture(File file, ExportOptions options) throws IOException {
    if (file == null || !file.isFile()) {
      return null;
    }
    BufferedImage image = ImageIO.read(file);
    if (image == null) {
      return null;
    }
    return encodeTexture(optimizeImage(image, options));
  }

  static TextureImage readTexture(HomeTexture texture) throws IOException {
    return readTexture(texture, ExportOptions.DEFAULT);
  }

  static TextureImage readTexture(HomeTexture texture, ExportOptions options) throws IOException {
    if (texture == null || texture.getImage() == null) {
      return null;
    }

    InputStream in = texture.getImage().openStream();
    try {
      BufferedImage image = ImageIO.read(in);
      if (image == null) {
        return null;
      }
      return encodeTexture(optimizeImage(image, options));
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

  private static TextureImage encodeTexture(BufferedImage image) throws IOException {
    boolean hasAlpha = image.getColorModel().hasAlpha();
    byte[] bytes = hasAlpha ? writePng(image) : writeJpeg(image);
    String mimeType = hasAlpha ? "image/png" : "image/jpeg";
    String extension = hasAlpha ? "png" : "jpg";
    return new TextureImage(bytes, mimeType, extension, digest(bytes));
  }

  private static byte[] writePng(BufferedImage image) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, "png", out);
    return out.toByteArray();
  }

  private static byte[] writeJpeg(BufferedImage image) throws IOException {
    BufferedImage rgbImage = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = rgbImage.createGraphics();
    try {
      graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      graphics.drawImage(image, 0, 0, null);
    } finally {
      graphics.dispose();
    }

    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
    MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(out);
    try {
      writer.setOutput(output);
      ImageWriteParam params = writer.getDefaultWriteParam();
      if (params.canWriteCompressed()) {
        params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        params.setCompressionQuality(0.82f);
      }
      writer.write(null, new IIOImage(rgbImage, null, null), params);
      output.flush();
      return out.toByteArray();
    } finally {
      writer.dispose();
      output.close();
    }
  }

  private static String digest(byte[] bytes) throws IOException {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(bytes);
      StringBuilder builder = new StringBuilder(hash.length * 2);
      for (byte value : hash) {
        builder.append(String.format("%02x", Integer.valueOf(value & 0xff)));
      }
      return builder.toString();
    } catch (NoSuchAlgorithmException ex) {
      throw new IOException("Couldn't hash texture bytes", ex);
    }
  }
}
