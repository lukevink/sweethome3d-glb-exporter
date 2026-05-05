package com.lvink.sweethome3d.glb;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

class ObjToGltfMeshParser {
  private final ExportOptions options;

  static class ParsedMesh {
    final String name;
    final GltfScene.Mesh flattenedMesh;
    final List<MeshPart> parts;

    ParsedMesh(String name, GltfScene.Mesh flattenedMesh, List<MeshPart> parts) {
      this.name = name;
      this.flattenedMesh = flattenedMesh;
      this.parts = parts;
    }
  }

  static class MeshPart {
    final String name;
    final GltfScene.Mesh mesh;

    MeshPart(String name, GltfScene.Mesh mesh) {
      this.name = name;
      this.mesh = mesh;
    }
  }

  ObjToGltfMeshParser() {
    this(ExportOptions.DEFAULT);
  }

  ObjToGltfMeshParser(ExportOptions options) {
    this.options = options != null ? options : ExportOptions.DEFAULT;
  }

  GltfScene.Mesh parse(File objFile, String meshName) throws IOException {
    return parseStructured(objFile, meshName).flattenedMesh;
  }

  ParsedMesh parseStructured(File objFile, String meshName) throws IOException {
    List<float[]> positions = new ArrayList<float[]>();
    List<float[]> normals = new ArrayList<float[]>();
    List<float[]> texCoords = new ArrayList<float[]>();
    Map<String, Material> materials = new MtlParser(options).parseReferencedMaterials(objFile);
    Map<String, Map<String, PrimitiveBuilder>> partBuilders = new LinkedHashMap<String, Map<String, PrimitiveBuilder>>();
    String currentMaterial = "default";
    String currentPart = meshName;

    BufferedReader reader = new BufferedReader(new FileReader(objFile));
    try {
      String line;
      while ((line = reader.readLine()) != null) {
        line = line.trim();
        if (line.length() == 0 || line.startsWith("#")) {
          continue;
        }
        String[] parts = line.split("\\s+");
        if ("v".equals(parts[0]) && parts.length >= 4) {
          positions.add(new float[] {parseFloat(parts[1]), parseFloat(parts[2]), parseFloat(parts[3])});
        } else if ("vn".equals(parts[0]) && parts.length >= 4) {
          normals.add(new float[] {parseFloat(parts[1]), parseFloat(parts[2]), parseFloat(parts[3])});
        } else if ("vt".equals(parts[0]) && parts.length >= 3) {
          texCoords.add(new float[] {parseFloat(parts[1]), parseFloat(parts[2])});
        } else if (("o".equals(parts[0]) || "g".equals(parts[0])) && parts.length >= 2) {
          currentPart = normalizePartName(joinParts(parts, 1), meshName);
        } else if ("usemtl".equals(parts[0]) && parts.length >= 2) {
          currentMaterial = parts[1];
        } else if ("f".equals(parts[0]) && parts.length >= 4) {
          Map<String, PrimitiveBuilder> materialBuilders = partBuilders.get(currentPart);
          if (materialBuilders == null) {
            materialBuilders = new LinkedHashMap<String, PrimitiveBuilder>();
            partBuilders.put(currentPart, materialBuilders);
          }
          PrimitiveBuilder builder = materialBuilders.get(currentMaterial);
          if (builder == null) {
            Material material = materials.get(currentMaterial);
            builder = new PrimitiveBuilder(material != null ? material : Material.DEFAULT);
            materialBuilders.put(currentMaterial, builder);
          }
          addFace(builder, parts, positions, normals, texCoords);
        }
      }
    } finally {
      reader.close();
    }

    List<MeshPart> meshParts = new ArrayList<MeshPart>();
    GltfScene.Mesh flattenedMesh = new GltfScene.Mesh();
    flattenedMesh.name = meshName;
    for (Map.Entry<String, Map<String, PrimitiveBuilder>> partEntry : partBuilders.entrySet()) {
      GltfScene.Mesh partMesh = new GltfScene.Mesh();
      partMesh.name = partEntry.getKey();
      for (PrimitiveBuilder builder : partEntry.getValue().values()) {
        GltfScene.Primitive primitive = builder.build();
        partMesh.primitives.add(primitive);
        flattenedMesh.primitives.add(primitive);
      }
      if (!partMesh.primitives.isEmpty()) {
        meshParts.add(new MeshPart(partEntry.getKey(), partMesh));
      }
    }
    if (meshParts.isEmpty()) {
      meshParts.add(new MeshPart(meshName, flattenedMesh));
    }
    return new ParsedMesh(meshName, flattenedMesh, meshParts);
  }

  private void addFace(PrimitiveBuilder builder,
                       String[] parts,
                       List<float[]> positions,
                       List<float[]> normals,
                       List<float[]> texCoords) {
    VertexRef[] refs = new VertexRef[parts.length - 1];
    for (int i = 1; i < parts.length; i++) {
      refs[i - 1] = parseVertexRef(parts[i], positions.size(), texCoords.size(), normals.size());
    }

    for (int i = 1; i < refs.length - 1; i++) {
      int a = builder.addVertex(refs[0], positions, normals, texCoords);
      int b = builder.addVertex(refs[i], positions, normals, texCoords);
      int c = builder.addVertex(refs[i + 1], positions, normals, texCoords);
      builder.addTriangle(a, b, c);
    }
  }

  private VertexRef parseVertexRef(String token, int positionCount, int texCoordCount, int normalCount) {
    String[] values = token.split("/", -1);
    VertexRef ref = new VertexRef();
    ref.position = resolveIndex(values[0], positionCount);
    if (values.length > 1 && values[1].length() > 0) {
      ref.texCoord = resolveIndex(values[1], texCoordCount);
    }
    if (values.length > 2 && values[2].length() > 0) {
      ref.normal = resolveIndex(values[2], normalCount);
    }
    return ref;
  }

  private int resolveIndex(String value, int count) {
    int index = Integer.parseInt(value);
    return index < 0 ? count + index : index - 1;
  }

  private static float parseFloat(String value) {
    return Float.parseFloat(value);
  }

  private static String joinParts(String[] values, int start) {
    StringBuilder builder = new StringBuilder();
    for (int i = start; i < values.length; i++) {
      if (builder.length() > 0) {
        builder.append(' ');
      }
      builder.append(values[i]);
    }
    return builder.toString();
  }

  private static String normalizePartName(String value, String fallback) {
    String trimmed = value != null ? value.trim() : "";
    if (trimmed.length() == 0 || "default".equalsIgnoreCase(trimmed)) {
      return fallback;
    }
    return trimmed;
  }

  private static class VertexRef {
    int position = -1;
    int texCoord = -1;
    int normal = -1;
  }

  private static class PrimitiveBuilder {
    private final List<Float> positions = new ArrayList<Float>();
    private final List<Float> normals = new ArrayList<Float>();
    private final List<Float> texCoords = new ArrayList<Float>();
    private final List<Integer> indices = new ArrayList<Integer>();
    private final Material material;

    PrimitiveBuilder(Material material) {
      this.material = material;
    }

    int addVertex(VertexRef ref,
                  List<float[]> sourcePositions,
                  List<float[]> sourceNormals,
                  List<float[]> sourceTexCoords) {
      float[] position = getOrDefault(sourcePositions, ref.position, new float[] {0f, 0f, 0f});
      positions.add(Float.valueOf(position[0]));
      positions.add(Float.valueOf(position[1]));
      positions.add(Float.valueOf(position[2]));

      float[] normal = getOrDefault(sourceNormals, ref.normal, new float[] {0f, 1f, 0f});
      normals.add(Float.valueOf(normal[0]));
      normals.add(Float.valueOf(normal[1]));
      normals.add(Float.valueOf(normal[2]));

      float[] texCoord = getOrDefault(sourceTexCoords, ref.texCoord, new float[] {0f, 0f});
      texCoords.add(Float.valueOf(texCoord[0]));
      texCoords.add(Float.valueOf(1f - texCoord[1]));
      return positions.size() / 3 - 1;
    }

    void addTriangle(int a, int b, int c) {
      indices.add(Integer.valueOf(a));
      indices.add(Integer.valueOf(b));
      indices.add(Integer.valueOf(c));
    }

    GltfScene.Primitive build() {
      GltfScene.Primitive primitive = new GltfScene.Primitive();
      primitive.positions = toFloatArray(positions);
      primitive.normals = toFloatArray(normals);
      primitive.texCoords = toFloatArray(texCoords);
      primitive.indices = toIntArray(indices);
      primitive.materialRgb = material.rgb;
      primitive.alpha = material.alpha;
      primitive.textureImage = material.textureImage;
      if (isDefaultNormals(primitive.normals)) {
        computeNormals(primitive);
      }
      return primitive;
    }

    private boolean isDefaultNormals(float[] values) {
      for (int i = 0; i < values.length; i += 3) {
        if (values[i] != 0f || values[i + 1] != 1f || values[i + 2] != 0f) {
          return false;
        }
      }
      return true;
    }

    private static float[] getOrDefault(List<float[]> values, int index, float[] fallback) {
      return index >= 0 && index < values.size() ? values.get(index) : fallback;
    }

    private static float[] toFloatArray(List<Float> values) {
      float[] result = new float[values.size()];
      for (int i = 0; i < values.size(); i++) {
        result[i] = values.get(i).floatValue();
      }
      return result;
    }

    private static int[] toIntArray(List<Integer> values) {
      int[] result = new int[values.size()];
      for (int i = 0; i < values.size(); i++) {
        result[i] = values.get(i).intValue();
      }
      return result;
    }

    private static void computeNormals(GltfScene.Primitive primitive) {
      for (int i = 0; i < primitive.indices.length; i += 3) {
        int ia = primitive.indices[i] * 3;
        int ib = primitive.indices[i + 1] * 3;
        int ic = primitive.indices[i + 2] * 3;
        float ax = primitive.positions[ia];
        float ay = primitive.positions[ia + 1];
        float az = primitive.positions[ia + 2];
        float bx = primitive.positions[ib];
        float by = primitive.positions[ib + 1];
        float bz = primitive.positions[ib + 2];
        float cx = primitive.positions[ic];
        float cy = primitive.positions[ic + 1];
        float cz = primitive.positions[ic + 2];
        float ux = bx - ax;
        float uy = by - ay;
        float uz = bz - az;
        float vx = cx - ax;
        float vy = cy - ay;
        float vz = cz - az;
        float nx = uy * vz - uz * vy;
        float ny = uz * vx - ux * vz;
        float nz = ux * vy - uy * vx;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length == 0f) {
          length = 1f;
        }
        nx /= length;
        ny /= length;
        nz /= length;
        for (int vertex = 0; vertex < 3; vertex++) {
          int offset = primitive.indices[i + vertex] * 3;
          primitive.normals[offset] = nx;
          primitive.normals[offset + 1] = ny;
          primitive.normals[offset + 2] = nz;
        }
      }
    }
  }

  private static class Material {
    static final Material DEFAULT = new Material(0xcccccc, 1f);
    int rgb;
    float alpha;
    TextureImage textureImage;

    Material(int rgb, float alpha) {
      this.rgb = rgb;
      this.alpha = alpha;
    }

    Material(int rgb, float alpha, TextureImage textureImage) {
      this.rgb = rgb;
      this.alpha = alpha;
      this.textureImage = textureImage;
    }
  }

  private static class MtlParser {
    private final ExportOptions options;

    MtlParser(ExportOptions options) {
      this.options = options != null ? options : ExportOptions.DEFAULT;
    }

    Map<String, Material> parseReferencedMaterials(File objFile) throws IOException {
      Map<String, Material> result = new HashMap<String, Material>();
      BufferedReader reader = new BufferedReader(new FileReader(objFile));
      try {
        String line;
        while ((line = reader.readLine()) != null) {
          line = line.trim();
          if (line.startsWith("mtllib ")) {
            String name = line.substring("mtllib ".length()).trim();
            File mtlFile = new File(objFile.getParentFile(), name);
            if (mtlFile.isFile()) {
              result.putAll(parse(mtlFile));
            }
          }
        }
      } finally {
        reader.close();
      }
      return result;
    }

    private Map<String, Material> parse(File mtlFile) throws IOException {
      Map<String, Material> materials = new HashMap<String, Material>();
      String current = null;
      int rgb = 0xcccccc;
      float alpha = 1f;
      TextureImage textureImage = null;

      BufferedReader reader = new BufferedReader(new FileReader(mtlFile));
      try {
        String line;
        while ((line = reader.readLine()) != null) {
          line = line.trim();
          if (line.length() == 0 || line.startsWith("#")) {
            continue;
          }
          String[] parts = line.split("\\s+");
          String command = parts[0].toLowerCase(Locale.US);
          if ("newmtl".equals(command) && parts.length >= 2) {
            if (current != null) {
              materials.put(current, new Material(rgb, alpha, textureImage));
            }
            current = parts[1];
            rgb = 0xcccccc;
            alpha = 1f;
            textureImage = null;
          } else if ("kd".equals(command) && parts.length >= 4) {
            int r = clampColor(parseFloat(parts[1]));
            int g = clampColor(parseFloat(parts[2]));
            int b = clampColor(parseFloat(parts[3]));
            rgb = (r << 16) | (g << 8) | b;
          } else if ("d".equals(command) && parts.length >= 2) {
            alpha = clamp01(parseFloat(parts[1]));
          } else if ("tr".equals(command) && parts.length >= 2) {
            alpha = 1f - clamp01(parseFloat(parts[1]));
          } else if ("map_kd".equals(command) && parts.length >= 2) {
            textureImage = readTexture(mtlFile, line.substring(parts[0].length()).trim(), options);
          }
        }
      } finally {
        reader.close();
      }

      if (current != null) {
        materials.put(current, new Material(rgb, alpha, textureImage));
      }
      return materials;
    }

    private static TextureImage readTexture(File mtlFile, String textureName, ExportOptions options) throws IOException {
      File textureFile = new File(textureName);
      if (!textureFile.isAbsolute()) {
        textureFile = new File(mtlFile.getParentFile(), textureName);
      }
      return TextureImageReader.readTexture(textureFile, options);
    }

    private static int clampColor(float value) {
      return Math.max(0, Math.min(255, Math.round(value * 255f)));
    }

    private static float clamp01(float value) {
      return Math.max(0f, Math.min(1f, value));
    }
  }
}
