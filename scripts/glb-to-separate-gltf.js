#!/usr/bin/env node
const fs = require("fs");
const path = require("path");

const input = process.argv[2];
const outputDir = process.argv[3];
if (!input || !outputDir) {
  console.error("Usage: node scripts/glb-to-separate-gltf.js input.glb output-dir");
  process.exit(1);
}

const glb = fs.readFileSync(input);
const readU32 = (offset) => glb.readUInt32LE(offset);
if (glb.slice(0, 4).toString() !== "glTF" || readU32(4) !== 2) {
  throw new Error("Input is not a GLB v2 file");
}

const jsonLength = readU32(12);
const jsonType = glb.slice(16, 20).toString();
if (jsonType !== "JSON") {
  throw new Error("First GLB chunk is not JSON");
}
const json = JSON.parse(glb.slice(20, 20 + jsonLength).toString("utf8").trim());
const binHeader = 20 + jsonLength;
const binLength = readU32(binHeader);
const binType = glb.slice(binHeader + 4, binHeader + 8).toString();
if (binType !== "BIN\u0000") {
  throw new Error("Second GLB chunk is not BIN");
}
const bin = glb.slice(binHeader + 8, binHeader + 8 + binLength);

fs.mkdirSync(outputDir, {recursive: true});
const baseName = path.basename(input, path.extname(input));
const binName = `${baseName}.bin`;
fs.writeFileSync(path.join(outputDir, binName), bin);

if (json.buffers && json.buffers[0]) {
  json.buffers[0].uri = binName;
}

for (let i = 0; i < (json.images || []).length; i++) {
  const image = json.images[i];
  if (image.bufferView == null) {
    continue;
  }
  const view = json.bufferViews[image.bufferView];
  const offset = view.byteOffset || 0;
  const bytes = bin.slice(offset, offset + view.byteLength);
  const extension = image.mimeType === "image/jpeg" ? "jpg" : "png";
  const imageName = `texture_${String(i).padStart(3, "0")}.${extension}`;
  fs.writeFileSync(path.join(outputDir, imageName), bytes);
  delete image.bufferView;
  image.uri = imageName;
}

json.bufferViews = (json.bufferViews || []).filter((view, index) => {
  return !(json.images || []).some((image) => image.uri && image.bufferView === index);
});

for (const image of json.images || []) {
  delete image.bufferView;
}

const gltfName = `${baseName}.gltf`;
fs.writeFileSync(path.join(outputDir, gltfName), JSON.stringify(json, null, 2));
console.log(path.join(outputDir, gltfName));
