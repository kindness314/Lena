const FORBIDDEN_DICT_KEYS = new Set<string>([
  "__proto__",
  "constructor",
  "prototype",
  ...Object.getOwnPropertyNames(Object.prototype),
]);

/**
 * 统一字典键白名单校验：拒绝空键、超长键，以及 `__proto__` / `constructor` / `toString` 等
 * 所有 `Object.prototype` 属性名（包含首尾空白包裹的变形键）。
 */
export function isSafeDictKey(key: string, maxLen = 96): boolean {
  const trimmed = key.trim();
  if (!trimmed || key.length > maxLen || trimmed.length > maxLen) return false;
  return !FORBIDDEN_DICT_KEYS.has(trimmed) && !FORBIDDEN_DICT_KEYS.has(key);
}

/**
 * 零分配 O(N) 线性预检 JSON 嵌套深度与结构节点总数，
 * 在调用 `JSON.parse` 前拦截深层 `[[[...`（防引擎调用栈溢出）与高密 `[0,0,...]` 内存放大攻击。
 */
export function validateJsonStructureBounds(raw: string, maxDepth = 24, maxTokens = 1_200_000): void {
  let inString = false;
  let escaped = false;
  let depth = 0;
  let tokens = 0;
  for (let i = 0; i < raw.length; i++) {
    const c = raw.charCodeAt(i);
    if (inString) {
      if (escaped) {
        escaped = false;
      } else if (c === 92 /* \ */) {
        escaped = true;
      } else if (c === 34 /* " */) {
        inString = false;
      }
      continue;
    }
    if (c === 34 /* " */) {
      inString = true;
    } else if (c === 123 /* { */ || c === 91 /* [ */) {
      if (++depth > maxDepth) throw new Error("备份 JSON 嵌套层级过深，已拒绝解析");
      if (++tokens > maxTokens) throw new Error("备份 JSON 结构节点过多，已拒绝解析");
    } else if (c === 125 /* } */ || c === 93 /* ] */) {
      if (depth > 0) depth--;
    } else if (c === 44 /* , */ || c === 58 /* : */) {
      if (++tokens > maxTokens) throw new Error("备份 JSON 结构节点过多，已拒绝解析");
    }
  }
}
