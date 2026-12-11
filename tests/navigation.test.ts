import { describe, expect, it } from 'vitest';
import { getSection, getLocalNavigation, sections } from '../src/core/navigation';

describe('section navigation', () => {
  it('consolidates primary navigation into 6 core sections', () => {
    expect(sections.map((s) => s.id)).toEqual(['chat', 'review', 'game', 'story', 'read', 'me']);
  });

  it('treats voice as a local chat destination', () => {
    expect(getSection('')).toBe('chat');
    expect(getSection('#/voice')).toBe('chat');
    expect(getLocalNavigation('chat', '#/voice').filter((item) => item.active).map((item) => item.href))
      .toEqual(['#/voice']);
  });

  it('merges novels, feed, and import under read while keeping sub-routes active', () => {
    expect(getSection('#/read')).toBe('read');
    expect(getSection('#/feed')).toBe('read');
    expect(getSection('#/feed/forum')).toBe('read');
    expect(getLocalNavigation('read', '#/read/121-1').filter((item) => item.active).map((item) => item.href))
      .toEqual(['#/read']);
    expect(getLocalNavigation('read', '#/feed/forum').filter((item) => item.active).map((item) => item.href))
      .toEqual(['#/feed']);
    expect(getLocalNavigation('read', '#/read/import').filter((item) => item.active).map((item) => item.href))
      .toEqual(['#/read/import']);
  });

  it('merges goals, wordbooks, and settings under me', () => {
    expect(getSection('#/goals')).toBe('me');
    expect(getSection('#/books')).toBe('me');
    expect(getSection('#/settings')).toBe('me');
    expect(getLocalNavigation('me', '#/books').map((item) => [item.href, item.active]))
      .toEqual([['#/goals', false], ['#/books', true], ['#/settings', false]]);
    expect(getLocalNavigation('me', '#/settings').filter((item) => item.active).map((item) => item.href))
      .toEqual(['#/settings']);
  });

  it('does not leak unrelated destinations into local navigation', () => {
    expect(getLocalNavigation('story', '#/story/letters').map((item) => [item.href, item.active]))
      .toEqual([['#/story', false], ['#/story/journal', false], ['#/story/letters', true]]);
    expect(getLocalNavigation('review', '#/review')).toEqual([]);
  });
});
