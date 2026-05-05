package com.lvink.sweethome3d.glb;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

class GlbWriter {
  private static final int GLB_MAGIC = 0x46546C67;
  private static final int JSON_CHUNK_TYPE = 0x4E4F534A;
  private static final int BIN_CHUNK_TYPE = 0x004E4942;
  private static final float CENTIMETERS_TO_METERS = 0.01f;

  void write(GltfScene scene, File output) throws IOException {
    write(scene, output, ExportOptions.DEFAULT);
  }

  void write(GltfScene scene, File output, ExportOptions options) throws IOException {
    options = options != null ? options : ExportOptions.DEFAULT;
    File outputDirectory = output.getParentFile() != null ? output.getParentFile() : new File(".");
    if (!outputDirectory.exists() && !outputDirectory.mkdirs()) {
      throw new IOException("Couldn't create output directory " + outputDirectory);
    }
    String outputBaseName = baseName(output);
    int[] imageCounter = new int[] {0};

    BinaryStore binary = new BinaryStore();
    List<Map<String, Object>> bufferViews = new ArrayList<Map<String, Object>>();
    List<Map<String, Object>> accessors = new ArrayList<Map<String, Object>>();
    List<Map<String, Object>> materials = new ArrayList<Map<String, Object>>();
    List<Map<String, Object>> images = new ArrayList<Map<String, Object>>();
    List<Map<String, Object>> textures = new ArrayList<Map<String, Object>>();
    List<Map<String, Object>> samplers = new ArrayList<Map<String, Object>>();
    List<Map<String, Object>> meshes = new ArrayList<Map<String, Object>>();
    Map<String, Integer> textureCache = new HashMap<String, Integer>();
    Map<String, Integer> materialCache = new HashMap<String, Integer>();

    for (GltfScene.Mesh mesh : scene.meshes) {
      Map<String, Object> meshJson = object();
      meshJson.put("name", mesh.name);
      List<Map<String, Object>> primitives = new ArrayList<Map<String, Object>>();
      for (GltfScene.Primitive primitive : mesh.primitives) {
        if (primitive.positions == null || primitive.positions.length == 0
            || primitive.indices == null || primitive.indices.length == 0) {
          continue;
        }
        scalePositions(primitive.positions, CENTIMETERS_TO_METERS);
        int positionAccessor = addFloatAccessor(binary, bufferViews, accessors,
            primitive.positions, "VEC3", true);
        normalizeNormals(primitive.normals);
        int normalAccessor = addFloatAccessor(binary, bufferViews, accessors,
            primitive.normals, "VEC3", false);
        int texCoordAccessor = -1;
        boolean hasTexture = primitive.textureImage != null && primitive.textureImage.bytes != null && primitive.textureImage.bytes.length > 0;
        if (hasTexture && primitive.texCoords != null && primitive.texCoords.length > 0) {
          texCoordAccessor = addFloatAccessor(binary, bufferViews, accessors,
              primitive.texCoords, "VEC2", false);
        }
        int indexAccessor = addIndexAccessor(binary, bufferViews, accessors, primitive.indices);
        int materialIndex = addMaterial(binary,
            bufferViews,
            images,
            textures,
            samplers,
            materials,
            textureCache,
            materialCache,
            primitive,
            options,
            outputDirectory,
            outputBaseName,
            imageCounter);

        Map<String, Object> attributes = object();
        attributes.put("POSITION", Integer.valueOf(positionAccessor));
        attributes.put("NORMAL", Integer.valueOf(normalAccessor));
        if (texCoordAccessor >= 0) {
          attributes.put("TEXCOORD_0", Integer.valueOf(texCoordAccessor));
        }

        Map<String, Object> primitiveJson = object();
        primitiveJson.put("attributes", attributes);
        primitiveJson.put("indices", Integer.valueOf(indexAccessor));
        primitiveJson.put("material", Integer.valueOf(materialIndex));
        primitiveJson.put("mode", Integer.valueOf(4));
        primitives.add(primitiveJson);
      }
      meshJson.put("primitives", primitives);
      meshes.add(meshJson);
    }

    List<Map<String, Object>> nodes = new ArrayList<Map<String, Object>>();
    for (GltfScene.Node node : scene.nodes) {
      Map<String, Object> nodeJson = object();
      nodeJson.put("name", node.name);
      if (node.mesh >= 0) {
        nodeJson.put("mesh", Integer.valueOf(node.mesh));
      }
      if (!node.children.isEmpty()) {
        nodeJson.put("children", node.children);
      }
      if (!node.extras.isEmpty()) {
        nodeJson.put("extras", node.extras);
      }
      nodes.add(nodeJson);
    }

    Map<String, Object> asset = object();
    asset.put("version", "2.0");
    asset.put("generator", "Sweet Home 3D GLB Exporter");

    Map<String, Object> buffer = object();
    buffer.put("byteLength", Integer.valueOf(binary.size()));
    if (options.isSeparateGltf()) {
      buffer.put("uri", outputBaseName + ".bin");
    }
    List<Map<String, Object>> buffers = new ArrayList<Map<String, Object>>();
    buffers.add(buffer);

    Map<String, Object> sceneJson = object();
    List<Integer> rootNodes = new ArrayList<Integer>();
    rootNodes.add(Integer.valueOf(scene.getSceneRoot()));
    sceneJson.put("nodes", rootNodes);
    List<Map<String, Object>> scenes = new ArrayList<Map<String, Object>>();
    scenes.add(sceneJson);

    Map<String, Object> gltf = object();
    gltf.put("asset", asset);
    gltf.put("scene", Integer.valueOf(0));
    gltf.put("scenes", scenes);
    gltf.put("nodes", nodes);
    gltf.put("meshes", meshes);
    gltf.put("materials", materials);
    if (!images.isEmpty()) {
      gltf.put("images", images);
      gltf.put("textures", textures);
      gltf.put("samplers", samplers);
    }
    gltf.put("buffers", buffers);
    gltf.put("bufferViews", bufferViews);
    gltf.put("accessors", accessors);

    if (options.isSeparateGltf()) {
      writeSeparateGltf(output, toJson(gltf), binary.toByteArray(), outputBaseName);
    } else {
      writeGlb(output, toJson(gltf), binary.toByteArray());
    }
  }

  private int addFloatAccessor(BinaryStore binary,
                               List<Map<String, Object>> bufferViews,
                               List<Map<String, Object>> accessors,
                               float[] values,
                               String type,
                               boolean includeMinMax) {
    binary.align(4);
    int offset = binary.size();
    binary.writeFloats(values);
    int length = values.length * 4;

    Map<String, Object> bufferView = object();
    bufferView.put("buffer", Integer.valueOf(0));
    bufferView.put("byteOffset", Integer.valueOf(offset));
    bufferView.put("byteLength", Integer.valueOf(length));
    bufferView.put("target", Integer.valueOf(34962));
    int bufferViewIndex = bufferViews.size();
    bufferViews.add(bufferView);

    Map<String, Object> accessor = object();
    accessor.put("bufferView", Integer.valueOf(bufferViewIndex));
    accessor.put("componentType", Integer.valueOf(5126));
    accessor.put("count", Integer.valueOf(componentCount(values, type)));
    accessor.put("type", type);
    if (includeMinMax && values.length >= 3) {
      accessor.put("min", min(values, 3));
      accessor.put("max", max(values, 3));
    }
    int accessorIndex = accessors.size();
    accessors.add(accessor);
    return accessorIndex;
  }

  private int addIndexAccessor(BinaryStore binary,
                               List<Map<String, Object>> bufferViews,
                               List<Map<String, Object>> accessors,
                               int[] indices) {
    binary.align(4);
    int offset = binary.size();
    int maxIndex = max(indices);
    boolean unsignedShort = maxIndex <= 65535;
    if (unsignedShort) {
      binary.writeShorts(indices);
    } else {
      binary.writeInts(indices);
    }
    int length = indices.length * (unsignedShort ? 2 : 4);

    Map<String, Object> bufferView = object();
    bufferView.put("buffer", Integer.valueOf(0));
    bufferView.put("byteOffset", Integer.valueOf(offset));
    bufferView.put("byteLength", Integer.valueOf(length));
    bufferView.put("target", Integer.valueOf(34963));
    int bufferViewIndex = bufferViews.size();
    bufferViews.add(bufferView);

    Map<String, Object> accessor = object();
    accessor.put("bufferView", Integer.valueOf(bufferViewIndex));
    accessor.put("componentType", Integer.valueOf(unsignedShort ? 5123 : 5125));
    accessor.put("count", Integer.valueOf(indices.length));
    accessor.put("type", "SCALAR");
    accessor.put("min", single(min(indices)));
    accessor.put("max", single(max(indices)));
    int accessorIndex = accessors.size();
    accessors.add(accessor);
    return accessorIndex;
  }

  private int addMaterial(BinaryStore binary,
                          List<Map<String, Object>> bufferViews,
                          List<Map<String, Object>> images,
                          List<Map<String, Object>> textures,
                          List<Map<String, Object>> samplers,
                          List<Map<String, Object>> materials,
                          Map<String, Integer> textureCache,
                          Map<String, Integer> materialCache,
                          GltfScene.Primitive primitive,
                          ExportOptions options,
                          File outputDirectory,
                          String outputBaseName,
                          int[] imageCounter) throws IOException {
    String materialKey = materialKey(primitive);
    Integer cachedMaterial = materialCache.get(materialKey);
    if (cachedMaterial != null) {
      return cachedMaterial.intValue();
    }

    Map<String, Object> pbr = object();
    pbr.put("baseColorFactor", colorFactor(primitive.materialRgb, primitive.alpha));
    if (primitive.textureImage != null && primitive.textureImage.bytes != null && primitive.textureImage.bytes.length > 0) {
      int textureIndex = addTexture(binary,
          bufferViews,
          images,
          textures,
          samplers,
          textureCache,
          primitive.textureImage,
          options,
          outputDirectory,
          outputBaseName,
          imageCounter);
      Map<String, Object> textureInfo = object();
      textureInfo.put("index", Integer.valueOf(textureIndex));
      pbr.put("baseColorTexture", textureInfo);
    }
    pbr.put("roughnessFactor", Float.valueOf(0.65f));
    pbr.put("metallicFactor", Float.valueOf(0f));

    Map<String, Object> material = object();
    material.put("pbrMetallicRoughness", pbr);
    if (primitive.alpha < 0.999f) {
      material.put("alphaMode", "BLEND");
    }
    if (primitive.doubleSided) {
      material.put("doubleSided", Boolean.TRUE);
    }
    int index = materials.size();
    materials.add(material);
    materialCache.put(materialKey, Integer.valueOf(index));
    return index;
  }

  private int addTexture(BinaryStore binary,
                         List<Map<String, Object>> bufferViews,
                         List<Map<String, Object>> images,
                         List<Map<String, Object>> textures,
                         List<Map<String, Object>> samplers,
                         Map<String, Integer> textureCache,
                         TextureImage textureImage,
                         ExportOptions options,
                         File outputDirectory,
                         String outputBaseName,
                         int[] imageCounter) throws IOException {
    Integer cachedTexture = textureCache.get(textureImage.cacheKey);
    if (cachedTexture != null) {
      return cachedTexture.intValue();
    }

    Map<String, Object> image = object();
    image.put("mimeType", textureImage.mimeType);
    if (options.isSeparateGltf()) {
      String imageName = outputBaseName + "_texture_" + zeroPad(imageCounter[0]++, 3) + "." + textureImage.extension;
      writeBytes(new File(outputDirectory, imageName), textureImage.bytes);
      image.put("uri", imageName);
    } else {
      binary.align(4);
      int offset = binary.size();
      binary.writeBytes(textureImage.bytes);

      Map<String, Object> bufferView = object();
      bufferView.put("buffer", Integer.valueOf(0));
      bufferView.put("byteOffset", Integer.valueOf(offset));
      bufferView.put("byteLength", Integer.valueOf(textureImage.bytes.length));
      int bufferViewIndex = bufferViews.size();
      bufferViews.add(bufferView);
      image.put("bufferView", Integer.valueOf(bufferViewIndex));
    }
    int imageIndex = images.size();
    images.add(image);

    Map<String, Object> texture = object();
    texture.put("source", Integer.valueOf(imageIndex));
    texture.put("sampler", Integer.valueOf(repeatSampler(samplers)));
    int textureIndex = textures.size();
    textures.add(texture);
    textureCache.put(textureImage.cacheKey, Integer.valueOf(textureIndex));
    return textureIndex;
  }

  private static String materialKey(GltfScene.Primitive primitive) {
    StringBuilder builder = new StringBuilder();
    builder.append(primitive.materialRgb)
        .append('|')
        .append(primitive.alpha)
        .append('|')
        .append(primitive.doubleSided);
    if (primitive.textureImage != null) {
      builder.append('|').append(primitive.textureImage.cacheKey);
    }
    return builder.toString();
  }

  private int repeatSampler(List<Map<String, Object>> samplers) {
    if (samplers.isEmpty()) {
      Map<String, Object> sampler = object();
      sampler.put("wrapS", Integer.valueOf(10497));
      sampler.put("wrapT", Integer.valueOf(10497));
      sampler.put("magFilter", Integer.valueOf(9729));
      sampler.put("minFilter", Integer.valueOf(9729));
      samplers.add(sampler);
    }
    return 0;
  }

  private void writeSeparateGltf(File output, String json, byte[] binary, String outputBaseName) throws IOException {
    File outputDirectory = output.getParentFile() != null ? output.getParentFile() : new File(".");
    writeBytes(new File(outputDirectory, outputBaseName + ".bin"), binary);
    writeBytes(output, json.getBytes(StandardCharsets.UTF_8));
  }

  private void writeGlb(File output, String json, byte[] binary) throws IOException {
    byte[] jsonBytes = pad(json.getBytes(StandardCharsets.UTF_8), (byte) 0x20);
    byte[] binBytes = pad(binary, (byte) 0x00);
    int totalLength = 12 + 8 + jsonBytes.length + 8 + binBytes.length;

    FileOutputStream out = new FileOutputStream(output);
    try {
      writeInt(out, GLB_MAGIC);
      writeInt(out, 2);
      writeInt(out, totalLength);
      writeInt(out, jsonBytes.length);
      writeInt(out, JSON_CHUNK_TYPE);
      out.write(jsonBytes);
      writeInt(out, binBytes.length);
      writeInt(out, BIN_CHUNK_TYPE);
      out.write(binBytes);
    } finally {
      out.close();
    }
  }

  private static void writeBytes(File output, byte[] bytes) throws IOException {
    FileOutputStream out = new FileOutputStream(output);
    try {
      out.write(bytes);
    } finally {
      out.close();
    }
  }

  private static String baseName(File file) {
    String name = file.getName();
    int dot = name.lastIndexOf('.');
    return dot > 0 ? name.substring(0, dot) : name;
  }

  private static String zeroPad(int value, int digits) {
    String text = String.valueOf(value);
    while (text.length() < digits) {
      text = "0" + text;
    }
    return text;
  }

  private static int componentCount(float[] values, String type) {
    if ("VEC2".equals(type)) {
      return values.length / 2;
    }
    if ("VEC3".equals(type)) {
      return values.length / 3;
    }
    return values.length;
  }

  private static void normalizeNormals(float[] normals) {
    if (normals == null) {
      return;
    }
    for (int i = 0; i + 2 < normals.length; i += 3) {
      float x = normals[i];
      float y = normals[i + 1];
      float z = normals[i + 2];
      float length = (float) Math.sqrt(x * x + y * y + z * z);
      if (length == 0f || Float.isNaN(length) || Float.isInfinite(length)) {
        normals[i] = 0f;
        normals[i + 1] = 1f;
        normals[i + 2] = 0f;
      } else {
        normals[i] = x / length;
        normals[i + 1] = y / length;
        normals[i + 2] = z / length;
      }
    }
  }

  private static void scalePositions(float[] positions, float scale) {
    if (positions == null || scale == 1f) {
      return;
    }
    for (int i = 0; i < positions.length; i++) {
      positions[i] *= scale;
    }
  }

  private static List<Float> min(float[] values, int stride) {
    List<Float> result = new ArrayList<Float>();
    for (int i = 0; i < stride; i++) {
      float value = Float.POSITIVE_INFINITY;
      for (int j = i; j < values.length; j += stride) {
        value = Math.min(value, values[j]);
      }
      result.add(Float.valueOf(value));
    }
    return result;
  }

  private static List<Float> max(float[] values, int stride) {
    List<Float> result = new ArrayList<Float>();
    for (int i = 0; i < stride; i++) {
      float value = Float.NEGATIVE_INFINITY;
      for (int j = i; j < values.length; j += stride) {
        value = Math.max(value, values[j]);
      }
      result.add(Float.valueOf(value));
    }
    return result;
  }

  private static int min(int[] values) {
    int result = Integer.MAX_VALUE;
    for (int value : values) {
      result = Math.min(result, value);
    }
    return result == Integer.MAX_VALUE ? 0 : result;
  }

  private static int max(int[] values) {
    int result = 0;
    for (int value : values) {
      result = Math.max(result, value);
    }
    return result;
  }

  private static List<Integer> single(int value) {
    List<Integer> result = new ArrayList<Integer>();
    result.add(Integer.valueOf(value));
    return result;
  }

  private static List<Float> colorFactor(int rgb, float alpha) {
    List<Float> color = new ArrayList<Float>();
    color.add(Float.valueOf(((rgb >> 16) & 0xff) / 255f));
    color.add(Float.valueOf(((rgb >> 8) & 0xff) / 255f));
    color.add(Float.valueOf((rgb & 0xff) / 255f));
    color.add(Float.valueOf(alpha));
    return color;
  }

  private static byte[] pad(byte[] values, byte padByte) {
    int paddedLength = (values.length + 3) & ~3;
    byte[] padded = new byte[paddedLength];
    System.arraycopy(values, 0, padded, 0, values.length);
    for (int i = values.length; i < padded.length; i++) {
      padded[i] = padByte;
    }
    return padded;
  }

  private static void writeInt(FileOutputStream out, int value) throws IOException {
    out.write(value & 0xff);
    out.write((value >>> 8) & 0xff);
    out.write((value >>> 16) & 0xff);
    out.write((value >>> 24) & 0xff);
  }

  private static Map<String, Object> object() {
    return new LinkedHashMap<String, Object>();
  }

  private static String toJson(Object value) {
    if (value == null) {
      return "null";
    }
    if (value instanceof String) {
      return quote((String) value);
    }
    if (value instanceof Number) {
      if (value instanceof Float) {
        float floatValue = ((Float) value).floatValue();
        if (Float.isNaN(floatValue) || Float.isInfinite(floatValue)) {
          return "0";
        }
        return Float.toString(floatValue);
      }
      if (value instanceof Double) {
        double doubleValue = ((Double) value).doubleValue();
        if (Double.isNaN(doubleValue) || Double.isInfinite(doubleValue)) {
          return "0";
        }
        return Double.toString(doubleValue);
      }
      return String.valueOf(value);
    }
    if (value instanceof Boolean) {
      return String.valueOf(value);
    }
    if (value instanceof Map) {
      StringBuilder json = new StringBuilder("{");
      boolean first = true;
      for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
        if (!first) {
          json.append(',');
        }
        first = false;
        json.append(quote(String.valueOf(entry.getKey()))).append(':').append(toJson(entry.getValue()));
      }
      json.append('}');
      return json.toString();
    }
    if (value instanceof Iterable) {
      StringBuilder json = new StringBuilder("[");
      boolean first = true;
      for (Object item : (Iterable<?>) value) {
        if (!first) {
          json.append(',');
        }
        first = false;
        json.append(toJson(item));
      }
      json.append(']');
      return json.toString();
    }
    return quote(String.valueOf(value));
  }

  private static String quote(String value) {
    StringBuilder result = new StringBuilder("\"");
    for (int i = 0; i < value.length(); i++) {
      char ch = value.charAt(i);
      switch (ch) {
        case '"':
          result.append("\\\"");
          break;
        case '\\':
          result.append("\\\\");
          break;
        case '\b':
          result.append("\\b");
          break;
        case '\f':
          result.append("\\f");
          break;
        case '\n':
          result.append("\\n");
          break;
        case '\r':
          result.append("\\r");
          break;
        case '\t':
          result.append("\\t");
          break;
        default:
          if (ch < 0x20) {
            String hex = Integer.toHexString(ch);
            result.append("\\u");
            for (int j = hex.length(); j < 4; j++) {
              result.append('0');
            }
            result.append(hex);
          } else {
            result.append(ch);
          }
      }
    }
    result.append('"');
    return result.toString();
  }

  private static class BinaryStore {
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    int size() {
      return out.size();
    }

    byte[] toByteArray() {
      return out.toByteArray();
    }

    void align(int alignment) {
      while (out.size() % alignment != 0) {
        out.write(0);
      }
    }

    void writeFloats(float[] values) {
      ByteBuffer buffer = ByteBuffer.allocate(values.length * 4);
      buffer.order(ByteOrder.LITTLE_ENDIAN);
      for (float value : values) {
        buffer.putFloat(value);
      }
      write(buffer.array());
    }

    void writeInts(int[] values) {
      ByteBuffer buffer = ByteBuffer.allocate(values.length * 4);
      buffer.order(ByteOrder.LITTLE_ENDIAN);
      for (int value : values) {
        buffer.putInt(value);
      }
      write(buffer.array());
    }

    void writeShorts(int[] values) {
      ByteBuffer buffer = ByteBuffer.allocate(values.length * 2);
      buffer.order(ByteOrder.LITTLE_ENDIAN);
      for (int value : values) {
        buffer.putShort((short) (value & 0xffff));
      }
      write(buffer.array());
    }

    void writeBytes(byte[] values) {
      write(values);
    }

    private void write(byte[] values) {
      out.write(values, 0, values.length);
    }
  }
}
