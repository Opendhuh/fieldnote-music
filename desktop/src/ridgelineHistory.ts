export const RIDGELINE_BINS = 220;

export type RidgelineHistory = [
  Float32Array,
  Float32Array,
  Float32Array,
  Float32Array,
  Float32Array,
];

const BAND_RANGES = [
  [0, 3],
  [3, 9],
  [9, 24],
  [24, 52],
  [52, 96],
] as const;

export function createRidgelineHistory(): RidgelineHistory {
  return [
    new Float32Array(RIDGELINE_BINS),
    new Float32Array(RIDGELINE_BINS),
    new Float32Array(RIDGELINE_BINS),
    new Float32Array(RIDGELINE_BINS),
    new Float32Array(RIDGELINE_BINS),
  ];
}

export function ridgelineBin(progress: number): number {
  return Math.floor(Math.max(0, Math.min(1, progress)) * (RIDGELINE_BINS - 1));
}

export function recordRidgelinePeaks(history: RidgelineHistory, frequencies: Uint8Array, bin: number) {
  for (let band = 0; band < BAND_RANGES.length; band++) {
    const [start, end] = BAND_RANGES[band];
    const limit = Math.min(end, frequencies.length);
    if (limit <= start) continue;

    let sum = 0;
    for (let index = start; index < limit; index++) {
      sum += frequencies[index];
    }
    const average = sum / ((limit - start) * 255);
    const energy = Math.min(1, Math.pow(average, 0.85) * 1.15);
    const historyBand = history[band];
    historyBand[bin] = Math.max(historyBand[bin], energy);
  }
}
