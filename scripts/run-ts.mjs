import { build } from "esbuild";
import { mkdirSync, rmSync, writeFileSync } from "node:fs";
import path from "node:path";
import { pathToFileURL } from "node:url";

const entry = process.argv[2];
if (!entry) {
  console.error("Usage: node scripts/run-ts.mjs <script.ts>");
  process.exit(1);
}

const tmpDir = path.join(process.cwd(), ".tmp");
mkdirSync(tmpDir, { recursive: true });
const outFile = path.join(tmpDir, `${path.basename(entry, ".ts")}.${process.pid}.mjs`);

try {
  const result = await build({
    entryPoints: [path.resolve(entry)],
    bundle: true,
    platform: "node",
    format: "esm",
    write: false,
  });
  writeFileSync(outFile, result.outputFiles[0].text, "utf8");
  await import(pathToFileURL(outFile).href);
} finally {
  rmSync(outFile, { force: true });
}
