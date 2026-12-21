import { describe, expect, it } from 'vitest';
import { combineBannerText } from '../../src/bannerText';

describe('combineBannerText', () => {
  it('hides the banner when there is nothing to say', () => {
    expect(combineBannerText(null, null, null)).toBeNull();
    expect(combineBannerText(undefined, null, null)).toBeNull();
    expect(combineBannerText('', null, null)).toBeNull();
  });

  it('shows the engine banner on its own', () => {
    expect(combineBannerText('Scene active: B', null, null)).toBe('Scene active: B');
  });

  it('shows the warning on its own', () => {
    expect(combineBannerText(null, null, 'Not saved')).toBe('Not saved');
  });

  it('keeps a queued write warning visible alongside the engine banner', () => {
    // Regression: scene A's write was refused and queued, then the user
    // opened scene B. The engine banner for B must not hide A's warning.
    expect(combineBannerText('Scene active: B', null, 'Not saved')).toBe('Scene active: B Not saved');
  });

  it('keeps the warning visible alongside the stale-scene notice', () => {
    expect(combineBannerText(null, 'Changed elsewhere', 'Not saved')).toBe('Changed elsewhere Not saved');
  });

  it('shows all three together', () => {
    expect(combineBannerText('Scene active: B', 'Changed elsewhere', 'Not saved')).toBe(
      'Scene active: B Changed elsewhere Not saved',
    );
  });
});
