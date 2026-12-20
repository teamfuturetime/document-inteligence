import { expect, it } from 'vitest';
import { advanceCounts } from './illustrativeCounts';

it('caps every stage at its predecessor even when the increment would skip over it', () => {
  let counts = { uploaded: 12, processed: 11, confirmed: 10, exported: 9 };
  for (const stage of ['exported', 'confirmed', 'processed'] as const) {
    counts = advanceCounts(counts, stage, 2);
    expect(advanceCounts(counts, stage, 1)).toEqual(counts);
  }
  expect(counts).toEqual({ uploaded: 12, processed: 12, confirmed: 11, exported: 10 });
  expect(advanceCounts(counts, 'uploaded', 2).uploaded).toBe(14);
});
