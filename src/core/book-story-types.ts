export type Passage = readonly [english: string, chinese: string];

export type Chapter = { title: Passage; text: readonly Passage[] };
export type StoryChoice = { label: Passage; consequence: Passage };
export type Approach = {
  choice: StoryChoice;
  hearing: readonly Passage[];
  proceed: StoryChoice;
  decisionLead: Passage;
  resolution?: { index: 0 | 1 | 2; choice: StoryChoice };
  aftermath: Passage;
  outcomes: readonly [readonly [Passage, Passage], readonly [Passage, Passage], readonly [Passage, Passage]];
};
export type Mission = {
  choice: StoryChoice;
  chapter: Chapter;
  approaches: readonly [Approach, Approach];
};
type Endings = readonly [Chapter, Chapter, Chapter];

export type BookStory = {
  title: Passage;
  opening: Chapter;
  openingChoice: StoryChoice;
  briefing: Chapter;
  missions: readonly [Mission, Mission, Mission, Mission];
  hearingTitle: Passage;
  decision: Chapter;
  resolutions: readonly [StoryChoice, StoryChoice, StoryChoice];
  endings: readonly [Endings, Endings, Endings, Endings];
  aftermathPosition?: "after";
  expansion: readonly [Chapter["text"], Chapter["text"], Chapter["text"], Chapter["text"], Chapter["text"], Chapter["text"]];
};

export type BookStoryCore = Omit<BookStory, "expansion">;
