package com.lvink.sweethome3d.glb;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class GltfScene {
  final List<Node> nodes = new ArrayList<Node>();
  final List<Mesh> meshes = new ArrayList<Mesh>();
  private int sceneRoot = -1;

  public int addNode(NodeBuilder builder) {
    nodes.add(builder.build());
    return nodes.size() - 1;
  }

  public void addChild(int parentNode, int childNode) {
    if (parentNode >= 0 && childNode >= 0) {
      nodes.get(parentNode).children.add(Integer.valueOf(childNode));
    }
  }

  public int addMesh(Mesh mesh) {
    meshes.add(mesh);
    return meshes.size() - 1;
  }

  public int getSceneRoot() {
    return sceneRoot;
  }

  public void setSceneRoot(int sceneRoot) {
    this.sceneRoot = sceneRoot;
  }

  public static class Node {
    String name;
    int mesh = -1;
    final List<Integer> children = new ArrayList<Integer>();
    final Map<String, String> extras = new LinkedHashMap<String, String>();
  }

  public static class NodeBuilder {
    private final Node node = new Node();

    public NodeBuilder name(String name) {
      node.name = name;
      return this;
    }

    public NodeBuilder mesh(int mesh) {
      node.mesh = mesh;
      return this;
    }

    public NodeBuilder extra(String key, Object value) {
      if (value != null) {
        node.extras.put(key, String.valueOf(value));
      }
      return this;
    }

    Node build() {
      return node;
    }
  }

  public static class Mesh {
    String name;
    final List<Primitive> primitives = new ArrayList<Primitive>();
  }

  public static class Primitive {
    float[] positions;
    float[] normals;
    float[] texCoords;
    int[] indices;
    int materialRgb = 0xcccccc;
    float alpha = 1f;
    boolean doubleSided;
    TextureImage textureImage;
  }
}
