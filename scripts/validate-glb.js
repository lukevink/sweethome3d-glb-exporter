#!/usr/bin/env node
const fs = require("fs");
const validator = require("gltf-validator");

const input = process.argv[2];
if (!input) {
  console.error("Usage: node scripts/validate-glb.js file.glb");
  process.exit(1);
}

validator.validateBytes(new Uint8Array(fs.readFileSync(input)), {uri: input, maxIssues: 1000})
  .then((report) => {
    const bySeverity = {};
    const byCode = {};
    for (const message of report.issues.messages) {
      bySeverity[message.severity] = (bySeverity[message.severity] || 0) + 1;
      byCode[message.code] = (byCode[message.code] || 0) + 1;
    }
    console.log(JSON.stringify({
      severityCounts: bySeverity,
      codeCounts: byCode,
      statistics: report.info,
      firstMessages: report.issues.messages.slice(0, 100)
    }, null, 2));
  })
  .catch((error) => {
    console.error(error);
    process.exit(1);
  });
