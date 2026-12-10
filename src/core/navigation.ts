export const sections = [
  { id: "chat", label: "聊天", href: "#/chat" },
  { id: "story", label: "剧情", href: "#/story" },
  { id: "books", label: "词书", href: "#/books" },
  { id: "read", label: "小说", href: "#/read" },
  { id: "feed", label: "资讯", href: "#/feed" },
  { id: "game", label: "游戏", href: "#/game" },
  { id: "review", label: "复习", href: "#/review" },
  { id: "goals", label: "目标", href: "#/goals" },
  { id: "settings", label: "设置", href: "#/settings" },
] as const;

export type Section = (typeof sections)[number]["id"];

interface Destination {
  label: string;
  href: string;
}

const navigation: Partial<Record<Section, readonly Destination[]>> = {
  chat: [{ label: "词汇练习", href: "#/chat" }, { label: "英语口语", href: "#/voice" }],
  story: [{ label: "主线", href: "#/story" }, { label: "任务簿", href: "#/story/journal" }, { label: "雨夜来信", href: "#/story/letters" }],
  read: [{ label: "书架", href: "#/read" }, { label: "导入", href: "#/read/import" }],
  feed: [{ label: "全部", href: "#/feed" }, { label: "论坛", href: "#/feed/forum" }, { label: "资讯", href: "#/feed/news" }],
  game: [{ label: "配对", href: "#/game" }, { label: "拼写", href: "#/game/spell" }, { label: "语境", href: "#/game/context" }, { label: "速记", href: "#/game/sprint" }],
};

export function getSection(hash: string): Section {
  const route = hash.replace(/^#\/?/, "").split("/", 1)[0];
  return route === "voice" ? "chat" : sections.find((section) => section.id === route)?.id ?? "chat";
}

export function getLocalNavigation(section: Section, hash: string): (Destination & { active: boolean })[] {
  const links = navigation[section];
  if (!links) return [];
  const active = links.find((link) => link.href === hash)?.href ?? links[0].href;
  return links.map((link) => ({ ...link, active: link.href === active }));
}
