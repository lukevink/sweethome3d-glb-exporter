package com.lvink.sweethome3d.glb;

import com.eteks.sweethome3d.model.HomePieceOfFurniture;

class BoxMeshBuilder {
  static GltfScene.Mesh createBoxMesh(HomePieceOfFurniture piece) {
    float halfWidth = piece.getWidth() / 2f;
    float halfDepth = piece.getDepth() / 2f;
    float height = piece.getHeight();
    float y0 = HomeGlbExporter.levelElevation(piece.getLevel()) + piece.getElevation();
    float y1 = y0 + height;

    float[][] corners = new float[][] {
        {-halfWidth, y0, -halfDepth}, { halfWidth, y0, -halfDepth},
        { halfWidth, y0,  halfDepth}, {-halfWidth, y0,  halfDepth},
        {-halfWidth, y1, -halfDepth}, { halfWidth, y1, -halfDepth},
        { halfWidth, y1,  halfDepth}, {-halfWidth, y1,  halfDepth}
    };

    for (int i = 0; i < corners.length; i++) {
      transformPlan(corners[i], piece);
    }

    int[] faces = new int[] {
        0, 1, 2, 0, 2, 3,
        4, 6, 5, 4, 7, 6,
        0, 4, 5, 0, 5, 1,
        1, 5, 6, 1, 6, 2,
        2, 6, 7, 2, 7, 3,
        3, 7, 4, 3, 4, 0
    };

    GltfScene.Primitive primitive = new GltfScene.Primitive();
    primitive.positions = new float[faces.length * 3];
    primitive.normals = new float[faces.length * 3];
    primitive.texCoords = new float[faces.length * 2];
    primitive.indices = new int[faces.length];
    primitive.materialRgb = HomeGlbExporter.colorOrDefault(piece.getColor(), 0xb7b7b7);

    for (int i = 0; i < faces.length; i++) {
      float[] point = corners[faces[i]];
      primitive.positions[i * 3] = point[0];
      primitive.positions[i * 3 + 1] = point[1];
      primitive.positions[i * 3 + 2] = point[2];
      primitive.indices[i] = i;
    }
    computeNormals(primitive);

    GltfScene.Mesh mesh = new GltfScene.Mesh();
    mesh.name = HomeGlbExporter.nonEmpty(piece.getName(), "Furniture");
    mesh.primitives.add(primitive);
    return mesh;
  }

  private static void transformPlan(float[] point, HomePieceOfFurniture piece) {
    float x = piece.isModelMirrored() ? -point[0] : point[0];
    float z = point[2];
    float angle = piece.getAngle();
    float cos = (float) Math.cos(angle);
    float sin = (float) Math.sin(angle);
    point[0] = piece.getX() + x * cos - z * sin;
    point[2] = piece.getY() + x * sin + z * cos;
  }

  private static void computeNormals(GltfScene.Primitive primitive) {
    for (int i = 0; i < primitive.indices.length; i += 3) {
      int base = i * 3;
      float ax = primitive.positions[base];
      float ay = primitive.positions[base + 1];
      float az = primitive.positions[base + 2];
      float bx = primitive.positions[base + 3];
      float by = primitive.positions[base + 4];
      float bz = primitive.positions[base + 5];
      float cx = primitive.positions[base + 6];
      float cy = primitive.positions[base + 7];
      float cz = primitive.positions[base + 8];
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
      for (int j = 0; j < 3; j++) {
        primitive.normals[(i + j) * 3] = nx;
        primitive.normals[(i + j) * 3 + 1] = ny;
        primitive.normals[(i + j) * 3 + 2] = nz;
      }
    }
  }
}
