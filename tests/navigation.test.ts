import { describe, expect, it } from 'vitest';
import { getSection, getLocalNavigation } from '../src/core/navigation';

describe('section navigation', () => {
  it('treats voice as a local chat destination', () => {
    expect(getSection('')).toBe('chat');
    expect(getSection('#/voice')).toBe('chat');
    expect(getLocalNavigation('chat', '#/voice').filter((item) => item.active).map((item) => item.href))
      .toEqual(['#/voice']);
  });

  it('does not leak unrelated destinations into local navigation', () => {
    expect(getLocalNavigation('story', '#/story/letters').map((item) => [item.href, item.active]))
      .toEqual([['#/story', false], ['#/story/journal', false], ['#/story/letters', true]]);
    expect(getLocalNavigation('feed', '#/feed/forum').filter((item) => item.active).map((item) => item.href))
      .toEqual(['#/feed/forum']);
    expect(getLocalNavigation('settings', '#/settings')).toEqual([]);
  });

  it('marks the default tab while an article is open', () => {
    expect(getLocalNavigation('read', '#/read/121-1').filter((item) => item.active).map((item) => item.href))
      .toEqual(['#/read']);
  });
});
