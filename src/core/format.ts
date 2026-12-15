/** 将未来的复习时间戳格式化为友好的相对时间文案（与 Android SrsEngine.formatDue 保持统一口径）。 */
export function formatDue(ms: number, now = Date.now()): string {
  const diff = ms - now;
  if (diff <= 0) return "现在";
  const minutes = Math.ceil(diff / 60_000);
  if (minutes < 60) return `${minutes} 分钟后`;
  const hours = Math.ceil(diff / 3_600_000);
  if (hours < 36) return `${hours} 小时后`;
  const days = Math.ceil(diff / 86_400_000);
  if (days < 30) return `${days} 天后`;
  return new Date(ms).toLocaleDateString("zh-CN", { month: "numeric", day: "numeric" });
}
