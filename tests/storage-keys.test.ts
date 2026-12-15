import fs from "node:fs";
import path from "node:path";
import { describe, expect, it } from "vitest";
import { PREF_KEYS } from "../src/core/prefs";
import {
  ALL_REGISTERED_STORAGE_KEYS,
  CROSS_TAB_GUARD_KEYS,
  STORAGE_KEY_REGISTRY,
  STORAGE_KEYS,
  storageKeysByCategory,
} from "../src/core/storage-keys";

function walkTs(dir: string): string[] {
  const out: string[] = [];
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) out.push(...walkTs(full));
    else if (entry.name.endsWith(".ts")) out.push(full);
  }
  return out;
}

describe("storage key registry integrity", () => {
  it("registers every pref key in PREF_KEYS and excludes device/cache keys from backup prefs", () => {
    const prefRegistryKeys = new Set(storageKeysByCategory("pref"));
    const prefModuleKeys = new Set<string>(Object.values(PREF_KEYS));
    expect(prefModuleKeys).toEqual(prefRegistryKeys);

    expect(prefModuleKeys.has(STORAGE_KEYS.voiceProvider)).toBe(false);
    expect(prefModuleKeys.has(STORAGE_KEYS.offlineMarks)).toBe(false);
    expect(prefModuleKeys.has(STORAGE_KEYS.feedOnline)).toBe(false);

    expect(CROSS_TAB_GUARD_KEYS.has(STORAGE_KEYS.state)).toBe(true);
    expect(CROSS_TAB_GUARD_KEYS.has(STORAGE_KEYS.campaign)).toBe(true);
    expect(CROSS_TAB_GUARD_KEYS.has(STORAGE_KEYS.importsV2)).toBe(true);
    expect(CROSS_TAB_GUARD_KEYS.has(STORAGE_KEYS.voiceProvider)).toBe(false);
    expect(CROSS_TAB_GUARD_KEYS.has(STORAGE_KEYS.feedOnline)).toBe(false);
  });

  it("ensures no src file outside storage-keys.ts hardcodes localStorage key literals", () => {
    const srcRoot = path.resolve(process.cwd(), "src");
    const registryFile = path.resolve(srcRoot, "core", "storage-keys.ts");
    const hardcoded: string[] = [];
    const keyLiteralPattern = /["']((?:cet6|lena)\.[A-Za-z0-9_.-]+)["']/g;
    const directStorageCallPattern = /localStorage\.(?:getItem|setItem|removeItem)\(\s*["']([^"']+)["']/g;

    for (const file of walkTs(srcRoot)) {
      if (path.resolve(file) === registryFile) continue;
      const content = fs.readFileSync(file, "utf8");
      for (const match of content.matchAll(directStorageCallPattern)) {
        hardcoded.push(`${path.relative(srcRoot, file)} -> ${match[1]}`);
      }
      for (const match of content.matchAll(keyLiteralPattern)) {
        const literal = match[1]!;
        if (ALL_REGISTERED_STORAGE_KEYS.has(literal)) {
          hardcoded.push(`${path.relative(srcRoot, file)} -> ${literal}`);
        }
      }
    }
    expect(hardcoded).toEqual([]);
  });

  it("has unique key strings across STORAGE_KEY_REGISTRY", () => {
    const keys = Object.values(STORAGE_KEY_REGISTRY).map((entry) => entry.key);
    expect(new Set(keys).size).toBe(keys.length);
  });
});
