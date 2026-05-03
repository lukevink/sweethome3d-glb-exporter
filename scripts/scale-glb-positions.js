#!/usr/bin/env node
const fs = require("fs");

const input = process.argv[2];
const output = process.argv[3];
const scale = Number(process.argv[4] || "0.01");
if (!input || !output || !Number.isFinite(scale)) {
  console.error("Usage: node scripts/scale-glb-positions.js input.glb output.glb [scale]");
  process.exit(1);
}

const glb = fs.readFileSync(input);
const readU32 = (offset) => glb.readUInt32LE(offset);
if (glb.slice(0, 4).toString() !== "glTF" || readU32(4) !== 2) {
  throw new Error("Input is not a GLB v2 file");
}

const jsonLength = readU32(12);
const json = JSON.parse(glb.slice(20, 20 + jsonLength).toString("utf8").trim());
const binHeader = 20 + jsonLength;
const binLength = readU32(binHeader);
const bin = Buffer.from(glb.slice(binHeader + 8, binHeader + 8 + binLength));

function recomputeBounds(accessor) {
  const view = json.bufferViews[accessor.bufferView];
  const stride = view.byteStride || 12;
  const base = (view.byteOffset || 0) + (accessor.byteOffset || 0);
  const min = [Infinity, Infinity, Infinity];
  const max = [-Infinity, -Infinity, -Infinity];
  for (let i = 0; i < accessor.count; i++) {
    const offset = base + i * stride;
    for (let axis = 0; axis < 3; axis++) {
      const value = bin.readFloatLE(offset + axis * 4);
      min[axis] = Math.min(min[axis], value);
      max[axis] = Math.max(max[axis], value);
    }
  }
  accessor.min = min;
  accessor.max = max;
}

for (const mesh of json.meshes || []) {
  for (const primitive of mesh.primitives || []) {
    const accessorIndex = primitive.attributes && primitive.attributes.POSITION;
    const accessor = json.accessors[accessorIndex];
    if (!accessor || accessor.componentType !== 5126 || accessor.type !== "VEC3") {
      continue;
    }
    const view = json.bufferViews[accessor.bufferView];
    const stride = view.byteStride || 12;
    const base = (view.byteOffset || 0) + (accessor.byteOffset || 0);
    for (let i = 0; i < accessor.count; i++) {
      const offset = base + i * stride;
      for (let axis = 0; axis < 3; axis++) {
        bin.writeFloatLE(bin.readFloatLE(offset + axis * 4) * scale, offset + axis * 4);
      }
    }
    recomputeBounds(accessor);
  }
}

const jsonRaw = Buffer.from(JSON.stringify(json), "utf8");
const jsonBytes = Buffer.concat([jsonRaw, Buffer.alloc((4 - jsonRaw.length % 4) % 4, 0x20)]);
const binBytes = Buffer.concat([bin, Buffer.alloc((4 - bin.length % 4) % 4)]);
const header = Buffer.alloc(12);
header.write("glTF", 0);
header.writeUInt32LE(2, 4);
header.writeUInt32LE(12 + 8 + jsonBytes.length + 8 + binBytes.length, 8);
const jsonChunk = Buffer.alloc(8);
jsonChunk.writeUInt32LE(jsonBytes.length, 0);
jsonChunk.write("JSON", 4);
const binChunk = Buffer.alloc(8);
binChunk.writeUInt32LE(binBytes.length, 0);
binChunk.write("BIN\0", 4);
fs.writeFileSync(output, Buffer.concat([header, jsonChunk, jsonBytes, binChunk, binBytes]));
console.log(output);
