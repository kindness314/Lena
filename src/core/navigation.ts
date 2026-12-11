export const sections = [
  { id: "chat", label: "聊天", href: "#/chat" },
  { id: "review", label: "复习", href: "#/review" },
  { id: "game", label: "游戏", href: "#/game" },
  { id: "story", label: "剧情", href: "#/story" },
  { id: "read", label: "阅读", href: "#/read" },
  { id: "me", label: "我的", href: "#/goals" },
] as const;

export type Section = (typeof sections)[number]["id"];

interface Destination {
  label: string;
  href: string;
}

const navigation: Partial<Record<Section, readonly Destination[]>> = {
  chat: [{ label: "词汇练习", href: "#/chat" }, { label: "英语口语", href: "#/voice" }],
  story: [{ label: "主线", href: "#/story" }, { label: "任务簿", href: "#/story/journal" }, { label: "雨夜来信", href: "#/story/letters" }],
  read: [{ label: "小说书架", href: "#/read" }, { label: "英文资讯", href: "#/feed" }, { label: "自导入", href: "#/read/import" }],
  game: [{ label: "词海连消", href: "#/game" }, { label: "字母拼图", href: "#/game/spell" }, { label: "短语特工", href: "#/game/context" }, { label: "猜词破译", href: "#/game/sprint" }],
  me: [{ label: "学习进度", href: "#/goals" }, { label: "词书", href: "#/books" }, { label: "设置", href: "#/settings" }],
};

export function getSection(hash: string): Section {
  const route = hash.replace(/^#\/?/, "").split(/[/?]/, 1)[0];
  if (route === "voice") return "chat";
  if (route === "feed") return "read";
  if (route === "goals" || route === "books" || route === "settings" || route === "me") return "me";
  return sections.find((section) => section.id === route)?.id ?? "chat";
}

export function getLocalNavigation(section: Section, hash: string): (Destination & { active: boolean })[] {
  const links = navigation[section];
  if (!links) return [];
  const cleanHash = hash.split("?", 1)[0];
  const exact = links.find((link) => link.href === cleanHash)?.href;
  let active = exact;
  if (!active) {
    let bestLen = -1;
    for (const link of links) {
      if (cleanHash.startsWith(`${link.href}/`) && link.href.length > bestLen) {
        active = link.href;
        bestLen = link.href.length;
      }
    }
  }
  active ??= links[0].href;
  return links.map((link) => ({ ...link, active: link.href === active }));
}
