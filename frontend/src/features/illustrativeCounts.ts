// Only used by the introduction. Each example document produces at most one file.
export const initialCounts = {
  uploaded: 128640,
  processed: 126382,
  confirmed: 112380,
  exported: 98725,
};

const previousStage = {
  uploaded: null,
  processed: 'uploaded',
  confirmed: 'processed',
  exported: 'confirmed',
} as const;

export function advanceCounts(
  counts: typeof initialCounts,
  stage: keyof typeof initialCounts,
  increment: 1 | 2,
) {
  const previous = previousStage[stage];
  const next = counts[stage] + increment;
  return { ...counts, [stage]: previous ? Math.min(next, counts[previous]) : next };
}
