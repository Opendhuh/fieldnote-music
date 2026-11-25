export const asciiTuning = {
  exposure: { label: "明度", min: 0, max: 1, step: 0.01 },
  saturation: { label: "饱和度", min: 0, max: 1.6, step: 0.01 },
  motion: { label: "动态幅度", min: 0, max: 1, step: 0.01 },
  density: { label: "字符精细度", min: 64, max: 256, step: 1 },
  paper: { label: "底色透出", min: 0, max: 1, step: 0.01 },
} as const;

export const asciiModes = {
  playback: "跟随播放",
  static: "静止",
  ambient: "环境微动",
} as const;

type AsciiTuning = Record<keyof typeof asciiTuning, number>;
export type AsciiSettings = AsciiTuning & { mode: keyof typeof asciiModes };
export const asciiFields = Object.keys(asciiTuning) as Array<keyof AsciiTuning>;

export const asciiPresets: { label: string; settings: AsciiTuning }[] = [
  { label: "人物立绘", settings: { density: 120, motion: 0.32, paper: 0.72, exposure: 0.82, saturation: 0.95 } },
  { label: "风景氛围", settings: { density: 92, motion: 0.78, paper: 0.60, exposure: 0.92, saturation: 1.20 } },
  { label: "机械终端", settings: { density: 72, motion: 0.18, paper: 0.25, exposure: 0.98, saturation: 0.70 } },
  { label: "极简待机", settings: { density: 84, motion: 0.10, paper: 0.40, exposure: 0.65, saturation: 0.80 } },
];

export const defaultAscii: AsciiSettings = { mode: "playback", ...asciiPresets[0].settings };

export function readAsciiSettings(value: unknown): AsciiSettings {
  const settings = { ...defaultAscii };
  if (!value || typeof value !== "object") return settings;
  const saved = value as Partial<AsciiSettings>;
  for (const key of asciiFields) {
    const number = saved[key];
    if (typeof number !== "number" || !Number.isFinite(number)) continue;
    const { min, max } = asciiTuning[key];
    settings[key] = Math.min(max, Math.max(min, key === "density" ? Math.round(number) : number));
  }
  if (saved.mode === "static" || saved.mode === "ambient") settings.mode = saved.mode;
  return settings;
}
