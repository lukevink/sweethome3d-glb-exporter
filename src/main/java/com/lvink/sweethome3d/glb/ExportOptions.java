package com.lvink.sweethome3d.glb;

class ExportOptions {
  enum OutputFormat {
    GLB,
    GLTF_SEPARATE
  }

  static final ExportOptions DEFAULT = new ExportOptions(false, false, OutputFormat.GLB);

  final boolean optimizeSizeAndPerformance;
  final boolean useCustomWallExporter;
  final OutputFormat outputFormat;

  ExportOptions(boolean optimizeSizeAndPerformance, boolean useCustomWallExporter, OutputFormat outputFormat) {
    this.optimizeSizeAndPerformance = optimizeSizeAndPerformance;
    this.useCustomWallExporter = useCustomWallExporter;
    this.outputFormat = outputFormat != null ? outputFormat : OutputFormat.GLB;
  }

  int maxTextureSize() {
    return optimizeSizeAndPerformance ? 512 : 0;
  }

  boolean isSeparateGltf() {
    return outputFormat == OutputFormat.GLTF_SEPARATE;
  }

  String fileExtension() {
    return isSeparateGltf() ? ".gltf" : ".glb";
  }
}
