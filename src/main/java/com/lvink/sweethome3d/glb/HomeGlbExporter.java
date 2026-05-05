package com.lvink.sweethome3d.glb;

import com.eteks.sweethome3d.j3d.HomePieceOfFurniture3D;
import com.eteks.sweethome3d.j3d.OBJWriter;
import com.eteks.sweethome3d.j3d.Wall3D;
import com.eteks.sweethome3d.model.Home;
import com.eteks.sweethome3d.model.HomeDoorOrWindow;
import com.eteks.sweethome3d.model.HomeFurnitureGroup;
import com.eteks.sweethome3d.model.HomeLight;
import com.eteks.sweethome3d.model.HomeObject;
import com.eteks.sweethome3d.model.HomePieceOfFurniture;
import com.eteks.sweethome3d.model.Level;
import com.eteks.sweethome3d.model.Room;
import com.eteks.sweethome3d.model.Sash;
import com.eteks.sweethome3d.model.Wall;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class HomeGlbExporter {
  private final Home home;
  private final ExportOptions options;

  public HomeGlbExporter(Home home) {
    this(home, ExportOptions.DEFAULT);
  }

  public HomeGlbExporter(Home home, ExportOptions options) {
    this.home = home;
    this.options = options != null ? options : ExportOptions.DEFAULT;
  }

  public void export(File output) throws IOException {
    File tempDir = createTempDirectory();
    try {
      GltfScene scene = new GltfScene();
      String projectName = projectName(home.getName());
      int rootNode = scene.addNode(new GltfScene.NodeBuilder()
          .name(safeName(projectName))
          .extra("type", "home")
          .extra("projectName", projectName));

      int roomsNode = scene.addNode(new GltfScene.NodeBuilder()
          .name("rooms")
          .extra("type", "roomCollection"));
      scene.addChild(rootNode, roomsNode);
      int floorsNode = scene.addNode(new GltfScene.NodeBuilder()
          .name("floors")
          .extra("type", "floorCollection"));
      scene.addChild(rootNode, floorsNode);
      int ceilingsNode = scene.addNode(new GltfScene.NodeBuilder()
          .name("ceilings")
          .extra("type", "ceilingCollection"));
      scene.addChild(rootNode, ceilingsNode);
      exportRooms(scene, roomsNode, floorsNode, ceilingsNode, tempDir);

      int wallsNode = scene.addNode(new GltfScene.NodeBuilder()
          .name("walls")
          .extra("type", "wallCollection"));
      scene.addChild(rootNode, wallsNode);
      exportWalls(scene, wallsNode, tempDir);

      Map<HomePieceOfFurniture, Integer> exported = new HashMap<HomePieceOfFurniture, Integer>();
      int doorsNode = scene.addNode(new GltfScene.NodeBuilder()
          .name("doors")
          .extra("type", "doorCollection"));
      scene.addChild(rootNode, doorsNode);
      int windowsNode = scene.addNode(new GltfScene.NodeBuilder()
          .name("windows")
          .extra("type", "windowCollection"));
      scene.addChild(rootNode, windowsNode);
      int lightsNode = scene.addNode(new GltfScene.NodeBuilder()
          .name("lights")
          .extra("type", "lightCollection"));
      scene.addChild(rootNode, lightsNode);
      exportSpecialFurniture(scene, doorsNode, windowsNode, lightsNode, tempDir, exported);

      int furnitureNode = scene.addNode(new GltfScene.NodeBuilder()
          .name("furniture")
          .extra("type", "furnitureCollection"));
      scene.addChild(rootNode, furnitureNode);
      exportFurniture(scene, furnitureNode, tempDir, exported);

      scene.setSceneRoot(rootNode);
      new GlbWriter().write(scene, output, options);
    } finally {
      deleteRecursively(tempDir);
    }
  }

  private void exportRooms(GltfScene scene,
                           int roomsNode,
                           int floorsNode,
                           int ceilingsNode,
                           File tempDir) throws IOException {
    List<Room> rooms = home.getRooms();
    for (int i = 0; i < rooms.size(); i++) {
      Room room = rooms.get(i);
      String roomIdText = roomIdText(room, i + 1);
      String roomName = nonEmpty(room.getName(), "Room " + (i + 1));
      int roomNode = scene.addNode(new GltfScene.NodeBuilder()
          .name(prefixedName("room", roomIdText + "_" + roomName))
          .extra("type", "room")
          .extra("displayName", room.getName())
          .extra("haEntity", objectProperty(room, "haEntity"))
          .extra("haTapAction", objectProperty(room, "haTapAction"))
          .extra("haService", objectProperty(room, "haService"))
          .extra("haTargetEntity", objectProperty(room, "haTargetEntity"))
          .extra("roomName", roomName)
          .extra("roomIdText", roomIdText)
          .extra("sweetHome3dId", room.getId()));
      scene.addChild(roomsNode, roomNode);

      if (room.isFloorVisible()) {
        GltfScene.Mesh floorMesh = RoomMeshBuilder.createFloorMesh(room, home, tempDir, options);
        int floorNode = scene.addNode(new GltfScene.NodeBuilder()
            .name(prefixedName("floor", roomIdText + "_" + roomName))
            .mesh(scene.addMesh(floorMesh))
            .extra("type", "floor")
            .extra("displayName", room.getName())
            .extra("roomName", roomName)
            .extra("roomIdText", roomIdText)
            .extra("sweetHome3dId", room.getId()));
        scene.addChild(floorsNode, floorNode);
      }

      if (room.isCeilingVisible()) {
        GltfScene.Mesh ceilingMesh = RoomMeshBuilder.createCeilingMesh(room, options);
        int ceilingNode = scene.addNode(new GltfScene.NodeBuilder()
            .name(prefixedName("ceiling", roomIdText + "_" + roomName))
            .mesh(scene.addMesh(ceilingMesh))
            .extra("type", "ceiling")
            .extra("displayName", room.getName())
            .extra("roomName", roomName)
            .extra("roomIdText", roomIdText)
            .extra("sweetHome3dId", room.getId()));
        scene.addChild(ceilingsNode, ceilingNode);
      }
    }
  }

  private void exportWalls(GltfScene scene, int parentNode, File tempDir) throws IOException {
    int index = 1;
    for (Wall wall : home.getWalls()) {
      GltfScene.Mesh mesh = exportSweetHome3DWallMesh(wall, tempDir);
      int wallNode = scene.addNode(new GltfScene.NodeBuilder()
          .name(prefixedName("wall", nonEmpty(wall.getId(), String.valueOf(index))))
          .mesh(scene.addMesh(mesh))
          .extra("type", "wall")
          .extra("displayName", wall.getId())
          .extra("sweetHome3dId", wall.getId()));
      scene.addChild(parentNode, wallNode);
      index++;
    }
  }

  private GltfScene.Mesh exportSweetHome3DWallMesh(Wall wall, File tempDir) throws IOException {
    File objFile = File.createTempFile("wall-", ".obj", tempDir);
    OBJWriter writer = new OBJWriter(objFile, "Generated by Sweet Home 3D GLB Exporter", -1);
    try {
      writer.writeNode(new Wall3D(wall, home, true, true),
          safeObjName(nonEmpty(wall.getId(), "wall")));
    } finally {
      writer.close();
    }

    GltfScene.Mesh mesh = new ObjToGltfMeshParser(options).parse(objFile,
        prefixedName("wall", nonEmpty(wall.getId(), "wall")));
    mesh.name = prefixedName("wall", nonEmpty(wall.getId(), "wall"));
    return mesh;
  }

  private void exportSpecialFurniture(GltfScene scene,
                                      int doorsNode,
                                      int windowsNode,
                                      int lightsNode,
                                      File tempDir,
                                      Map<HomePieceOfFurniture, Integer> exported) throws IOException {
    List<HomePieceOfFurniture> allFurniture = home.getFurniture();
    for (HomePieceOfFurniture piece : allFurniture) {
      exportSpecialFurniture(scene, piece, doorsNode, windowsNode, lightsNode, tempDir, exported);
    }
  }

  private void exportSpecialFurniture(GltfScene scene,
                                      HomePieceOfFurniture piece,
                                      int doorsNode,
                                      int windowsNode,
                                      int lightsNode,
                                      File tempDir,
                                      Map<HomePieceOfFurniture, Integer> exported) throws IOException {
    if (piece instanceof HomeFurnitureGroup) {
      HomeFurnitureGroup group = (HomeFurnitureGroup) piece;
      int lightGroupNode = lightsNode;
      if (containsLights(group)) {
        lightGroupNode = scene.addNode(new GltfScene.NodeBuilder()
            .name(prefixedName("light", nonEmpty(group.getName(), "Group")))
            .extra("type", "lightGroup")
            .extra("displayName", group.getName())
            .extra("sweetHome3dId", group.getId()));
        scene.addChild(lightsNode, lightGroupNode);
      }
      for (HomePieceOfFurniture child : group.getFurniture()) {
        exportSpecialFurniture(scene, child, doorsNode, windowsNode, lightGroupNode, tempDir, exported);
      }
    } else if (piece instanceof HomeLight) {
      exportLightPiece(scene, lightsNode, piece, tempDir, exported);
    } else if (piece instanceof HomeDoorOrWindow) {
      String prefix = isWindow((HomeDoorOrWindow) piece) ? "window" : "door";
      exportDoorOrWindowPiece(scene, "window".equals(prefix) ? windowsNode : doorsNode,
          (HomeDoorOrWindow) piece, prefix, tempDir, exported);
    }
  }

  private void exportFurniture(GltfScene scene,
                               int parentNode,
                               File tempDir,
                               Map<HomePieceOfFurniture, Integer> exported) throws IOException {
    List<HomePieceOfFurniture> furniture = home.getFurniture();
    for (HomePieceOfFurniture piece : furniture) {
      exportPiece(scene, parentNode, piece, tempDir, exported);
    }
  }

  private int exportPiece(GltfScene scene,
                          int parentNode,
                          HomePieceOfFurniture piece,
                          File tempDir,
                          Map<HomePieceOfFurniture, Integer> exported) throws IOException {
    Integer existing = exported.get(piece);
    if (existing != null) {
      return existing.intValue();
    }

    if (!piece.isVisible()) {
      return -1;
    }

    if (isSpecialFurniture(piece)) {
      return -1;
    }

    String name = nonEmpty(piece.getName(), "Furniture");
    if (piece instanceof HomeFurnitureGroup) {
      HomeFurnitureGroup group = (HomeFurnitureGroup) piece;
      if (!containsRegularFurniture(group)) {
        return -1;
      }
      int groupNode = scene.addNode(new GltfScene.NodeBuilder()
          .name(prefixedName("furniture", name))
          .extra("type", "furnitureGroup")
          .extra("sweetHome3dId", group.getId()));
      scene.addChild(parentNode, groupNode);
      exported.put(piece, Integer.valueOf(groupNode));

      for (HomePieceOfFurniture child : group.getFurniture()) {
        exportPiece(scene, groupNode, child, tempDir, exported);
      }
      return groupNode;
    }

    return exportSimplePiece(scene, parentNode, piece, "furniture", tempDir, exported);
  }

  private int exportSimplePiece(GltfScene scene,
                                int parentNode,
                                HomePieceOfFurniture piece,
                                String prefix,
                                File tempDir,
                                Map<HomePieceOfFurniture, Integer> exported) throws IOException {
    Integer existing = exported.get(piece);
    if (existing != null) {
      return existing.intValue();
    }
    if (!piece.isVisible()) {
      return -1;
    }

    String name = nonEmpty(piece.getName(), "Furniture");
    GltfScene.Mesh mesh = exportFurnitureMesh(piece, tempDir);
    mesh.name = prefixedName(prefix, name);
    int meshIndex = scene.addMesh(mesh);
    int pieceNode = scene.addNode(new GltfScene.NodeBuilder()
        .name(prefixedName(prefix, name))
        .mesh(meshIndex)
        .extra("type", prefix)
        .extra("displayName", name)
        .extra("sweetHome3dId", piece.getId())
        .extra("catalogId", piece.getCatalogId()));
    scene.addChild(parentNode, pieceNode);
    exported.put(piece, Integer.valueOf(pieceNode));
    return pieceNode;
  }

  private int exportDoorOrWindowPiece(GltfScene scene,
                                      int parentNode,
                                      HomeDoorOrWindow piece,
                                      String prefix,
                                      File tempDir,
                                      Map<HomePieceOfFurniture, Integer> exported) throws IOException {
    Integer existing = exported.get(piece);
    if (existing != null) {
      return existing.intValue();
    }
    if (!piece.isVisible()) {
      return -1;
    }

    String name = nonEmpty(piece.getName(), "Furniture");
    ObjToGltfMeshParser.ParsedMesh parsedMesh = exportFurnitureMeshStructured(piece, tempDir);
    GltfScene.NodeBuilder nodeBuilder = new GltfScene.NodeBuilder()
        .name(prefixedName(prefix, name))
        .extra("type", prefix)
        .extra("displayName", name)
        .extra("sweetHome3dId", piece.getId())
        .extra("catalogId", piece.getCatalogId());
    addSashExtras(nodeBuilder, piece);
    int pieceNode = scene.addNode(nodeBuilder);
    scene.addChild(parentNode, pieceNode);

    if (parsedMesh.parts.size() <= 1) {
      GltfScene.Mesh mesh = parsedMesh.flattenedMesh;
      mesh.name = prefixedName(prefix, name);
      scene.nodes.get(pieceNode).mesh = scene.addMesh(mesh);
    } else {
      for (int i = 0; i < parsedMesh.parts.size(); i++) {
        ObjToGltfMeshParser.MeshPart part = parsedMesh.parts.get(i);
        String partName = nonEmpty(part.name, "part-" + (i + 1));
        GltfScene.Mesh mesh = part.mesh;
        mesh.name = prefixedName(prefix, name + "_" + safeName(partName));
        int childNode = scene.addNode(new GltfScene.NodeBuilder()
            .name(prefixedName(prefix, name + "_" + safeName(partName)))
            .mesh(scene.addMesh(mesh))
            .extra("type", prefix + "Part")
            .extra("displayName", partName)
            .extra("partIndex", Integer.valueOf(i))
            .extra("partName", partName)
            .extra("sweetHome3dId", piece.getId()));
        scene.addChild(pieceNode, childNode);
      }
    }

    exported.put(piece, Integer.valueOf(pieceNode));
    return pieceNode;
  }

  private int exportLightPiece(GltfScene scene,
                               int parentNode,
                               HomePieceOfFurniture piece,
                               File tempDir,
                               Map<HomePieceOfFurniture, Integer> exported) throws IOException {
    Integer existing = exported.get(piece);
    if (existing != null) {
      return existing.intValue();
    }
    if (!piece.isVisible()) {
      return -1;
    }

    LightMetadata lightMetadata = lightMetadata(piece);
    GltfScene.Mesh mesh = exportFurnitureMesh(piece, tempDir);
    mesh.name = prefixedName("light", lightMetadata.exportName);
    int meshIndex = scene.addMesh(mesh);
    GltfScene.NodeBuilder nodeBuilder = new GltfScene.NodeBuilder()
        .name(prefixedName("light", lightMetadata.exportName))
        .mesh(meshIndex)
        .extra("type", "light")
        .extra("displayName", piece.getName())
        .extra("haEntity", objectProperty(piece, "haEntity"))
        .extra("lightCategory", lightMetadata.category)
        .extra("ceilingLight", Boolean.valueOf(lightMetadata.ceilingLight))
        .extra("sweetHome3dId", piece.getId())
        .extra("catalogId", piece.getCatalogId());
    int pieceNode = scene.addNode(nodeBuilder);
    scene.addChild(parentNode, pieceNode);
    exported.put(piece, Integer.valueOf(pieceNode));
    return pieceNode;
  }

  private static boolean isSpecialFurniture(HomePieceOfFurniture piece) {
    return piece instanceof HomeLight || piece instanceof HomeDoorOrWindow;
  }

  private static boolean containsRegularFurniture(HomeFurnitureGroup group) {
    for (HomePieceOfFurniture child : group.getFurniture()) {
      if (child instanceof HomeFurnitureGroup) {
        if (containsRegularFurniture((HomeFurnitureGroup) child)) {
          return true;
        }
      } else if (!isSpecialFurniture(child) && child.isVisible()) {
        return true;
      }
    }
    return false;
  }

  private static boolean containsLights(HomeFurnitureGroup group) {
    for (HomePieceOfFurniture child : group.getFurniture()) {
      if (child instanceof HomeFurnitureGroup) {
        if (containsLights((HomeFurnitureGroup) child)) {
          return true;
        }
      } else if (child instanceof HomeLight && child.isVisible()) {
        return true;
      }
    }
    return false;
  }

  private static boolean isWindow(HomeDoorOrWindow piece) {
    return piece.getElevation() > 0.01f;
  }

  private static LightMetadata lightMetadata(HomePieceOfFurniture piece) {
    String rawName = nonEmpty(piece.getName(), "Light");
    String customCategory = normalizeLightCategory(objectProperty(piece, "glbLightType"));
    if (customCategory == null) {
      customCategory = normalizeLightCategory(objectProperty(piece, "lightType"));
    }

    String strippedName = stripLightMarker(rawName);
    String inferredCategory = inferredLightCategory(rawName);
    String category = customCategory != null ? customCategory : inferredCategory;
    if (category == null) {
      category = "standard";
    }

    String exportName = strippedName != null ? strippedName : rawName;
    return new LightMetadata(exportName, category, "ceilinglight".equals(category));
  }

  private static String inferredLightCategory(String name) {
    String normalized = normalizeLightCategory(name);
    if (normalized == null) {
      return null;
    }
    if (normalized.startsWith("ceilinglight")) {
      return "ceilinglight";
    }
    return null;
  }

  private static String stripLightMarker(String name) {
    if (name == null) {
      return null;
    }
    String[] prefixes = new String[] {
        "ceilinglight.",
        "ceilinglight_",
        "ceilinglight-",
        "ceilinglight:",
        "ceiling_light.",
        "ceiling_light_",
        "ceiling_light-",
        "ceiling_light:"
    };
    String lowerName = name.toLowerCase();
    for (String prefix : prefixes) {
      if (lowerName.startsWith(prefix)) {
        return name.substring(prefix.length());
      }
    }
    return null;
  }

  private static String normalizeLightCategory(String value) {
    if (value == null) {
      return null;
    }
    String normalized = value.trim().toLowerCase().replaceAll("[^a-z0-9]+", "");
    return normalized.length() > 0 ? normalized : null;
  }

  private GltfScene.Mesh exportFurnitureMesh(HomePieceOfFurniture piece, File tempDir) throws IOException {
    if (piece.getModel() == null) {
      return BoxMeshBuilder.createBoxMesh(piece);
    }

    File objFile = File.createTempFile("piece-", ".obj", tempDir);
    OBJWriter writer = new OBJWriter(objFile, "Generated by Sweet Home 3D GLB Exporter", -1);
    try {
      HomePieceOfFurniture3D piece3D = new HomePieceOfFurniture3D(piece, home, true, true);
      writer.writeNode(piece3D, safeObjName(nonEmpty(piece.getName(), "Furniture")));
    } finally {
      writer.close();
    }

    GltfScene.Mesh mesh = new ObjToGltfMeshParser(options).parse(objFile, nonEmpty(piece.getName(), "Furniture"));
    if (mesh.primitives.isEmpty()) {
      return BoxMeshBuilder.createBoxMesh(piece);
    }
    return mesh;
  }

  private ObjToGltfMeshParser.ParsedMesh exportFurnitureMeshStructured(HomePieceOfFurniture piece, File tempDir) throws IOException {
    if (piece.getModel() == null) {
      GltfScene.Mesh mesh = BoxMeshBuilder.createBoxMesh(piece);
      return new ObjToGltfMeshParser.ParsedMesh(
          nonEmpty(piece.getName(), "Furniture"),
          mesh,
          java.util.Collections.singletonList(new ObjToGltfMeshParser.MeshPart(nonEmpty(piece.getName(), "Furniture"), mesh)));
    }

    File objFile = File.createTempFile("piece-", ".obj", tempDir);
    OBJWriter writer = new OBJWriter(objFile, "Generated by Sweet Home 3D GLB Exporter", -1);
    try {
      HomePieceOfFurniture3D piece3D = new HomePieceOfFurniture3D(piece, home, true, true);
      writer.writeNode(piece3D, safeObjName(nonEmpty(piece.getName(), "Furniture")));
    } finally {
      writer.close();
    }

    ObjToGltfMeshParser.ParsedMesh parsedMesh =
        new ObjToGltfMeshParser(options).parseStructured(objFile, nonEmpty(piece.getName(), "Furniture"));
    if (parsedMesh.flattenedMesh.primitives.isEmpty()) {
      GltfScene.Mesh mesh = BoxMeshBuilder.createBoxMesh(piece);
      return new ObjToGltfMeshParser.ParsedMesh(
          nonEmpty(piece.getName(), "Furniture"),
          mesh,
          java.util.Collections.singletonList(new ObjToGltfMeshParser.MeshPart(nonEmpty(piece.getName(), "Furniture"), mesh)));
    }
    return parsedMesh;
  }

  private static String roomIdText(Room room, int index) {
    String id = objectProperty(room, "glbId");
    if (id == null) {
      id = objectProperty(room, "presetId");
    }
    if (id == null) {
      id = objectProperty(room, "idText");
    }
    if (id == null) {
      id = room.getId();
    }
    return nonEmpty(id, "room-" + index);
  }

  private static String objectProperty(HomeObject object, String propertyName) {
    Object value = object.getProperty(propertyName);
    return value != null ? String.valueOf(value) : null;
  }

  static float levelElevation(Level level) {
    return level != null ? level.getElevation() : 0f;
  }

  static int colorOrDefault(Integer color, int fallbackRgb) {
    return color != null ? color.intValue() : fallbackRgb;
  }

  static String nonEmpty(String value, String fallback) {
    return value != null && value.trim().length() > 0 ? value.trim() : fallback;
  }

  static String safeName(String value) {
    return nonEmpty(value, "unnamed").replaceAll("[^A-Za-z0-9_.-]+", "_");
  }

  static String prefixedName(String prefix, String value) {
    String safeValue = safeName(value);
    String lowerSafeValue = safeValue.toLowerCase();
    String lowerPrefix = prefix.toLowerCase();
    if (lowerSafeValue.startsWith(lowerPrefix + ".") || lowerSafeValue.startsWith(lowerPrefix + "_")) {
      return safeValue;
    }
    return prefix + "_" + safeValue;
  }

  static String projectName(String homeName) {
    String projectName = nonEmpty(homeName, "SweetHome3D").replace('\\', '/');
    int slashIndex = projectName.lastIndexOf('/');
    if (slashIndex >= 0) {
      projectName = projectName.substring(slashIndex + 1);
    }
    if (projectName.toLowerCase().endsWith(".sh3d")) {
      projectName = projectName.substring(0, projectName.length() - ".sh3d".length());
    }
    return nonEmpty(projectName, "SweetHome3D");
  }

  private static String safeObjName(String value) {
    return safeName(value).replace('-', '_').replace('.', '_');
  }

  private static File createTempDirectory() throws IOException {
    File base = File.createTempFile("sh3d-glb-", "");
    if (!base.delete() || !base.mkdirs()) {
      throw new IOException("Couldn't create temporary directory " + base);
    }
    return base;
  }

  private static void deleteRecursively(File file) {
    if (file == null || !file.exists()) {
      return;
    }
    File[] children = file.listFiles();
    if (children != null) {
      for (File child : children) {
        deleteRecursively(child);
      }
    }
    file.delete();
  }

  private static void addSashExtras(GltfScene.NodeBuilder nodeBuilder, HomeDoorOrWindow piece) {
    Sash[] sashes = piece.getSashes();
    if (sashes == null) {
      return;
    }
    nodeBuilder.extra("sashCount", Integer.valueOf(sashes.length));
    for (int i = 0; i < sashes.length; i++) {
      Sash sash = sashes[i];
      nodeBuilder
          .extra("sash." + i + ".xAxis", Float.valueOf(sash.getXAxis()))
          .extra("sash." + i + ".yAxis", Float.valueOf(sash.getYAxis()))
          .extra("sash." + i + ".width", Float.valueOf(sash.getWidth()))
          .extra("sash." + i + ".startAngle", Float.valueOf(sash.getStartAngle()))
          .extra("sash." + i + ".endAngle", Float.valueOf(sash.getEndAngle()));
    }
  }

  private static class LightMetadata {
    final String exportName;
    final String category;
    final boolean ceilingLight;

    LightMetadata(String exportName, String category, boolean ceilingLight) {
      this.exportName = exportName;
      this.category = category;
      this.ceilingLight = ceilingLight;
    }
  }
}
