package com.lvink.sweethome3d.glb;

class TextureImage {
  final byte[] bytes;
  final String mimeType;
  final String extension;
  final String cacheKey;

  TextureImage(byte[] bytes, String mimeType, String extension, String cacheKey) {
    this.bytes = bytes;
    this.mimeType = mimeType;
    this.extension = extension;
    this.cacheKey = cacheKey;
  }
}
