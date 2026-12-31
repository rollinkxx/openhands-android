#!/usr/bin/env node
// Builds the browser bundle for the Kitsune Maple 3D mascot. The app does not
// load this bundle at runtime: it is only the source page for the frame renderer
// (tools/kitsune/render.html + render_server.py), whose frames are packed into
// app/src/main/assets/kitsune/frames.pack by tools/kitsune/pack_frames.py.
//
// Three.js is not committed to this repository. The script fetches the pinned
// three@0.160.0 module build (or reuses THREE_MODULE_PATH / build/kitsune cache),
// checks its SHA-256, then wraps it together with tools/kitsune/kitsune.js in one
// classic script.
//
// Run from the repo root:  node tools/kitsune/build.mjs

import { createHash } from "node:crypto";
import { existsSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), "../..");
const THREE_VERSION = "0.160.0";
const THREE_SHA256 = "76dea8151bc9352aef3528b4262e249b2604f62543828328db978d060d61a495";
const THREE_URL = `https://unpkg.com/three@${THREE_VERSION}/build/three.module.js`;
const CACHE = resolve(ROOT, "build/kitsune/three.module.js");
const SRC = resolve(ROOT, "tools/kitsune/kitsune.js");
const OUT = resolve(ROOT, "build/kitsune/kitsune.bundle.js");

function sha256(text) {
  return createHash("sha256").update(text).digest("hex");
}

async function loadThree() {
  const candidates = [];
  if (process.env.THREE_MODULE_PATH) candidates.push(resolve(process.env.THREE_MODULE_PATH));
  candidates.push(CACHE);
  for (const path of candidates) {
    if (existsSync(path)) {
      const text = readFileSync(path, "utf8");
      if (sha256(text) === THREE_SHA256) return text;
      console.warn(`Ignoring ${path}: SHA-256 does not match the pinned Three.js.`);
    }
  }
  console.log(`Downloading three@${THREE_VERSION} ...`);
  const response = await fetch(THREE_URL);
  if (!response.ok) throw new Error(`Failed to download Three.js: HTTP ${response.status}`);
  const text = await response.text();
  if (sha256(text) !== THREE_SHA256) {
    throw new Error(`Three.js SHA-256 mismatch for ${THREE_URL}`);
  }
  mkdirSync(dirname(CACHE), { recursive: true });
  writeFileSync(CACHE, text);
  return text;
}

function wrapThree(source) {
  const marker = "\nexport {";
  const start = source.lastIndexOf(marker);
  if (start < 0) throw new Error("Could not find the export block in three.module.js");
  const end = source.indexOf("};", start);
  if (end < 0) throw new Error("Could not find the end of the export block in three.module.js");
  const body = source.slice(0, start);
  if (/^\s*(import|export)\s/m.test(body)) {
    throw new Error("three.module.js contains unexpected import/export statements before its export block");
  }
  const entries = source
    .slice(start + marker.length, end)
    .split(",")
    .map((part) => part.trim())
    .filter(Boolean)
    .map((part) => {
      const [local, exported] = part.split(/\s+as\s+/);
      return `${exported || local}: ${local}`;
    });
  return `const THREE = (function () {\n${body}\nreturn { ${entries.join(", ")} };\n})();`;
}

function wrapKitsune(source) {
  let text = source.replace(
    /^import \* as THREE from "\.\/vendor\/three\.module\.js";\r?\n/,
    "// THREE is provided by the bundle.\n",
  );
  if (text === source) throw new Error("Could not find the Three.js import in kitsune.js");
  if (!/^export function mountKitsune\(/m.test(text)) {
    throw new Error("Could not find 'export function mountKitsune' in kitsune.js");
  }
  text = text.replace(/^export function mountKitsune\(/m, "function mountKitsune(");
  return text;
}

const three = await loadThree();
const kitsune = wrapKitsune(readFileSync(SRC, "utf8"));
const bundle = `(function () {\n"use strict";\n${wrapThree(three)}\n${kitsune}\nwindow.mountKitsune = mountKitsune;\n})();\n`;
mkdirSync(dirname(OUT), { recursive: true });
writeFileSync(OUT, bundle);
console.log(`Wrote ${OUT} (${bundle.length} bytes, sha256 ${sha256(bundle).slice(0, 16)}...)`);
