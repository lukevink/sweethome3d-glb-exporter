package com.lvink.sweethome3d.glb;

import com.eteks.sweethome3d.model.HomeTexture;
import com.eteks.sweethome3d.model.Level;
import com.eteks.sweethome3d.model.Wall;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

class WallMeshBuilder {
  static GltfScene.Mesh createWallMesh(Wall wall, ExportOptions options) throws IOException {
    float[][] points = wall.getPoints();
    float bottom = HomeGlbExporter.levelElevation(wall.getLevel());
    float top = bottom + wallHeight(wall);

    MeshBuilder leftBuilder = createBuilder(
        colorOrDefault(wall.getLeftSideColor(), 0xe0ded8),
        wall.getLeftSideTexture(),
        options);
    MeshBuilder rightBuilder = createBuilder(
        colorOrDefault(wall.getRightSideColor(), 0xe0ded8),
        wall.getRightSideTexture(),
        options);
    MeshBuilder capBuilder = createBuilder(
        colorOrDefault(wall.getTopColor(), 0xe0ded8),
        null,
        options);

    float dx = wall.getXEnd() - wall.getXStart();
    float dz = wall.getYEnd() - wall.getYStart();
    float length = (float) Math.sqrt(dx * dx + dz * dz);
    if (length == 0f) {
      length = 1f;
    }
    float ux = dx / length;
    float uz = dz / length;
    float leftNx = -uz;
    float leftNz = ux;

    for (int i = 0; i < points.length; i++) {
      float[] a = points[i];
      float[] b = points[(i + 1) % points.length];
      float edgeDx = b[0] - a[0];
      float edgeDz = b[1] - a[1];
      float edgeLength = (float) Math.sqrt(edgeDx * edgeDx + edgeDz * edgeDz);
      float parallel = edgeLength > 0f ? Math.abs((edgeDx / edgeLength) * ux + (edgeDz / edgeLength) * uz) : 0f;
      float midX = (a[0] + b[0]) / 2f;
      float midZ = (a[1] + b[1]) / 2f;
      float side = (midX - wall.getXStart()) * leftNx + (midZ - wall.getYStart()) * leftNz;
      MeshBuilder builder = parallel > 0.5f
          ? (side >= 0f ? leftBuilder : rightBuilder)
          : capBuilder;
      builder.addQuad(
          a[0], bottom, a[1],
          b[0], bottom, b[1],
          b[0], top, b[1],
          a[0], top, a[1]);
    }

    List<Integer> capTriangles = triangulate(points);
    for (int i = 0; i < capTriangles.size(); i += 3) {
      float[] a = points[capTriangles.get(i).intValue()];
      float[] b = points[capTriangles.get(i + 1).intValue()];
      float[] c = points[capTriangles.get(i + 2).intValue()];
      capBuilder.addCapTriangle(
          a[0], top, a[1],
          c[0], top, c[1],
          b[0], top, b[1]);
      capBuilder.addCapTriangle(
          a[0], bottom, a[1],
          b[0], bottom, b[1],
          c[0], bottom, c[1]);
    }

    GltfScene.Mesh mesh = new GltfScene.Mesh();
    mesh.name = HomeGlbExporter.prefixedName("wall", HomeGlbExporter.nonEmpty(wall.getId(), "wall"));
    addPrimitive(mesh, leftBuilder);
    addPrimitive(mesh, rightBuilder);
    addPrimitive(mesh, capBuilder);
    return mesh;
  }

  private static MeshBuilder createBuilder(int color, HomeTexture texture, ExportOptions options) throws IOException {
    return new MeshBuilder(color,
        TextureImageReader.readPng(texture, options),
        texture != null && texture.getWidth() > 0f ? texture.getWidth() : 100f,
        texture != null && texture.getHeight() > 0f ? texture.getHeight() : 100f);
  }

  private static void addPrimitive(GltfScene.Mesh mesh, MeshBuilder builder) {
    if (builder.hasGeometry()) {
      mesh.primitives.add(builder.build());
    }
  }

  private static int colorOrDefault(Integer color, int fallback) {
    return color != null ? color.intValue() : fallback;
  }

  private static float wallHeight(Wall wall) {
    Float height = wall.getHeight();
    if (height != null) {
      return height.floatValue();
    }
    Level level = wall.getLevel();
    return level != null ? level.getHeight() : 250f;
  }

  private static List<Integer> triangulate(float[][] points) {
    List<Integer> triangles = new ArrayList<Integer>();
    if (points.length < 3) {
      return triangles;
    }

    List<Integer> remaining = new ArrayList<Integer>();
    boolean ccw = signedArea(points) > 0;
    for (int i = 0; i < points.length; i++) {
      remaining.add(Integer.valueOf(i));
    }

    int guard = points.length * points.length;
    while (remaining.size() > 3 && guard-- > 0) {
      boolean clipped = false;
      for (int i = 0; i < remaining.size(); i++) {
        int prev = remaining.get((i + remaining.size() - 1) % remaining.size()).intValue();
        int current = remaining.get(i).intValue();
        int next = remaining.get((i + 1) % remaining.size()).intValue();
        if (!isConvex(points[prev], points[current], points[next], ccw)
            || containsAnyPoint(points, remaining, prev, current, next)) {
          continue;
        }
        addTriangle(triangles, prev, current, next, ccw);
        remaining.remove(i);
        clipped = true;
        break;
      }
      if (!clipped) {
        break;
      }
    }

    if (remaining.size() == 3) {
      addTriangle(triangles,
          remaining.get(0).intValue(),
          remaining.get(1).intValue(),
          remaining.get(2).intValue(),
          ccw);
    }
    return triangles;
  }

  private static void addTriangle(List<Integer> triangles, int a, int b, int c, boolean ccw) {
    if (ccw) {
      triangles.add(Integer.valueOf(a));
      triangles.add(Integer.valueOf(b));
      triangles.add(Integer.valueOf(c));
    } else {
      triangles.add(Integer.valueOf(a));
      triangles.add(Integer.valueOf(c));
      triangles.add(Integer.valueOf(b));
    }
  }

  private static float signedArea(float[][] points) {
    float area = 0f;
    for (int i = 0; i < points.length; i++) {
      float[] a = points[i];
      float[] b = points[(i + 1) % points.length];
      area += a[0] * b[1] - b[0] * a[1];
    }
    return area * 0.5f;
  }

  private static boolean isConvex(float[] a, float[] b, float[] c, boolean ccw) {
    float cross = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
    return ccw ? cross > 0.0001f : cross < -0.0001f;
  }

  private static boolean containsAnyPoint(float[][] points, List<Integer> remaining, int a, int b, int c) {
    for (Integer index : remaining) {
      int value = index.intValue();
      if (value != a && value != b && value != c
          && pointInTriangle(points[value], points[a], points[b], points[c])) {
        return true;
      }
    }
    return false;
  }

  private static boolean pointInTriangle(float[] p, float[] a, float[] b, float[] c) {
    float area = Math.abs(cross(a, b, c));
    float area1 = Math.abs(cross(p, a, b));
    float area2 = Math.abs(cross(p, b, c));
    float area3 = Math.abs(cross(p, c, a));
    return Math.abs(area - (area1 + area2 + area3)) < 0.01f;
  }

  private static float cross(float[] a, float[] b, float[] c) {
    return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
  }

  private static class MeshBuilder {
    private final List<Float> positions = new ArrayList<Float>();
    private final List<Float> normals = new ArrayList<Float>();
    private final List<Float> texCoords = new ArrayList<Float>();
    private final List<Integer> indices = new ArrayList<Integer>();
    private final int color;
    private final byte[] texturePng;
    private final float textureWidth;
    private final float textureHeight;

    MeshBuilder(int color, byte[] texturePng, float textureWidth, float textureHeight) {
      this.color = color;
      this.texturePng = texturePng;
      this.textureWidth = textureWidth;
      this.textureHeight = textureHeight;
    }

    boolean hasGeometry() {
      return !indices.isEmpty();
    }

    void addQuad(float ax, float ay, float az,
                 float bx, float by, float bz,
                 float cx, float cy, float cz,
                 float dx, float dy, float dz) {
      float width = distance(ax, az, bx, bz);
      float height = Math.max(Math.abs(dy - ay), Math.abs(cy - by));
      addTriangle(
          ax, ay, az, 0f, 0f,
          bx, by, bz, width / textureWidth, 0f,
          cx, cy, cz, width / textureWidth, height / textureHeight);
      addTriangle(
          ax, ay, az, 0f, 0f,
          cx, cy, cz, width / textureWidth, height / textureHeight,
          dx, dy, dz, 0f, height / textureHeight);
    }

    void addCapTriangle(float ax, float ay, float az,
                        float bx, float by, float bz,
                        float cx, float cy, float cz) {
      addTriangle(
          ax, ay, az, ax / textureWidth, az / textureHeight,
          bx, by, bz, bx / textureWidth, bz / textureHeight,
          cx, cy, cz, cx / textureWidth, cz / textureHeight);
    }

    private void addTriangle(float ax, float ay, float az, float au, float av,
                             float bx, float by, float bz, float bu, float bv,
                             float cx, float cy, float cz, float cu, float cv) {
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

      addVertex(ax, ay, az, nx, ny, nz, au, av);
      addVertex(bx, by, bz, nx, ny, nz, bu, bv);
      addVertex(cx, cy, cz, nx, ny, nz, cu, cv);
    }

    private void addVertex(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
      int index = positions.size() / 3;
      positions.add(Float.valueOf(x));
      positions.add(Float.valueOf(y));
      positions.add(Float.valueOf(z));
      normals.add(Float.valueOf(nx));
      normals.add(Float.valueOf(ny));
      normals.add(Float.valueOf(nz));
      texCoords.add(Float.valueOf(u));
      texCoords.add(Float.valueOf(v));
      indices.add(Integer.valueOf(index));
    }

    GltfScene.Primitive build() {
      GltfScene.Primitive primitive = new GltfScene.Primitive();
      primitive.positions = toFloatArray(positions);
      primitive.normals = toFloatArray(normals);
      primitive.texCoords = toFloatArray(texCoords);
      primitive.indices = toIntArray(indices);
      primitive.materialRgb = color;
      primitive.texturePng = texturePng;
      primitive.doubleSided = true;
      return primitive;
    }

    private static float distance(float ax, float az, float bx, float bz) {
      float dx = bx - ax;
      float dz = bz - az;
      return (float) Math.sqrt(dx * dx + dz * dz);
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
  }
}
