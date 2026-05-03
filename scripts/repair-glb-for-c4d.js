#!/usr/bin/env node
const fs = require("fs");

const input = process.argv[2];
const output = process.argv[3];
if (!input || !output) {
  console.error("Usage: node scripts/repair-glb-for-c4d.js input.glb output.glb");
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
const bin = Buffer.from(glb.slice(binHeader + 8, binHeader + 8 + binLength));

function componentByteSize(componentType) {
  return {5120: 1, 5121: 1, 5122: 2, 5123: 2, 5125: 4, 5126: 4}[componentType];
}

function componentCount(type) {
  return {SCALAR: 1, VEC2: 2, VEC3: 3, VEC4: 4, MAT2: 4, MAT3: 9, MAT4: 16}[type];
}

function readComponent(buffer, offset, componentType) {
  switch (componentType) {
    case 5120: return buffer.readInt8(offset);
    case 5121: return buffer.readUInt8(offset);
    case 5122: return buffer.readInt16LE(offset);
    case 5123: return buffer.readUInt16LE(offset);
    case 5125: return buffer.readUInt32LE(offset);
    case 5126: return buffer.readFloatLE(offset);
    default: throw new Error(`Unsupported componentType ${componentType}`);
  }
}

function recomputeAccessorBounds(accessor) {
  if (!accessor.min && !accessor.max) {
    return;
  }
  const view = json.bufferViews[accessor.bufferView];
  const compSize = componentByteSize(accessor.componentType);
  const comps = componentCount(accessor.type);
  const stride = view.byteStride || compSize * comps;
  const base = (view.byteOffset || 0) + (accessor.byteOffset || 0);
  const min = new Array(comps).fill(Number.POSITIVE_INFINITY);
  const max = new Array(comps).fill(Number.NEGATIVE_INFINITY);

  for (let i = 0; i < accessor.count; i++) {
    const elementOffset = base + i * stride;
    for (let j = 0; j < comps; j++) {
      const value = readComponent(bin, elementOffset + j * compSize, accessor.componentType);
      if (value < min[j]) min[j] = value;
      if (value > max[j]) max[j] = value;
    }
  }

  if (accessor.min) accessor.min = min;
  if (accessor.max) accessor.max = max;
}

function normalizeNormalAccessor(accessorIndex) {
  const accessor = json.accessors[accessorIndex];
  if (!accessor || accessor.componentType !== 5126 || accessor.type !== "VEC3") {
    return;
  }
  const view = json.bufferViews[accessor.bufferView];
  const stride = view.byteStride || 12;
  const base = (view.byteOffset || 0) + (accessor.byteOffset || 0);
  for (let i = 0; i < accessor.count; i++) {
    const offset = base + i * stride;
    let x = bin.readFloatLE(offset);
    let y = bin.readFloatLE(offset + 4);
    let z = bin.readFloatLE(offset + 8);
    const length = Math.sqrt(x * x + y * y + z * z);
    if (!Number.isFinite(length) || length === 0) {
      x = 0; y = 1; z = 0;
    } else {
      x /= length; y /= length; z /= length;
    }
    bin.writeFloatLE(x, offset);
    bin.writeFloatLE(y, offset + 4);
    bin.writeFloatLE(z, offset + 8);
  }
}

for (const mesh of json.meshes || []) {
  for (const primitive of mesh.primitives || []) {
    if (primitive.attributes && primitive.attributes.NORMAL != null) {
      normalizeNormalAccessor(primitive.attributes.NORMAL);
    }
    const material = json.materials && primitive.material != null ? json.materials[primitive.material] : null;
    const textured = !!(material && material.pbrMetallicRoughness && material.pbrMetallicRoughness.baseColorTexture);
    if (!textured && primitive.attributes) {
      delete primitive.attributes.TEXCOORD_0;
    }
  }
}

for (const accessor of json.accessors || []) {
  recomputeAccessorBounds(accessor);
}

if (json.textures && json.textures.length > 0) {
  json.samplers = [{wrapS: 33071, wrapT: 33071, magFilter: 9729, minFilter: 9729}];
  for (const texture of json.textures) {
    texture.sampler = 0;
  }
}

const jsonBytesRaw = Buffer.from(JSON.stringify(json), "utf8");
const jsonPadding = (4 - (jsonBytesRaw.length % 4)) % 4;
const jsonBytes = Buffer.concat([jsonBytesRaw, Buffer.alloc(jsonPadding, 0x20)]);
const binPadding = (4 - (bin.length % 4)) % 4;
const binBytes = Buffer.concat([bin, Buffer.alloc(binPadding, 0)]);
const totalLength = 12 + 8 + jsonBytes.length + 8 + binBytes.length;
const header = Buffer.alloc(12);
header.write("glTF", 0);
header.writeUInt32LE(2, 4);
header.writeUInt32LE(totalLength, 8);
const jsonChunkHeader = Buffer.alloc(8);
jsonChunkHeader.writeUInt32LE(jsonBytes.length, 0);
jsonChunkHeader.write("JSON", 4);
const binChunkHeader = Buffer.alloc(8);
binChunkHeader.writeUInt32LE(binBytes.length, 0);
binChunkHeader.write("BIN\0", 4);

fs.writeFileSync(output, Buffer.concat([header, jsonChunkHeader, jsonBytes, binChunkHeader, binBytes]));
console.log(output);
