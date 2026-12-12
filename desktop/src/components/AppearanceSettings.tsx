import { useMemo, useRef, useState, type CSSProperties, type ReactNode } from "react";
import { ChevronDown, ImagePlus } from "lucide-react";
import { WaveProgress } from "./WaveProgress";
import { formatMs } from "../types";
import type { RidgelineHistory } from "../ridgelineHistory";
import { RidgelineProgress } from "./RidgelineProgress";
import { OscilloscopeProgress } from "./OscilloscopeProgress";
import { PlayerArtwork } from "./PlayerArtwork";
import { LyricsPanel } from "./LyricsPanel";
import type { LyricLine, Track } from "../types";
import type { AppearanceImage } from "../useWallpaper";
import { asciiFields, asciiModes, asciiPresets, asciiTuning, defaultAscii, readAsciiSettings, type AsciiSettings } from "../asciiSettings";
import { storageKeys } from "../services/storage";
import { AsciiScreen } from "./AsciiScreen";

const themes = {
  cool: "陶瓷白",
  night: "石墨黑",
  paper: "暖纸手账",
  orange: "工业灰橙",
  glacier: "冰川白",
  deep: "深海星空",
  alpine: "翡翠溪流",
};
const themeSwatches: Record<keyof typeof themes, [string, string]> = {
  cool: ["#E6EAEF", "#1E2229"],
  night: ["#1C1F26", "#3A4150"],
  paper: ["#F4EFE6", "#8C7A6B"],
  orange: ["#D5D7DB", "#FC8416"],
  glacier: ["#F2F7FA", "#00C8E0"],
  deep: ["#101B2D", "#2D6CDF"],
  alpine: ["#E4F0EC", "#4DF0B2"],
};
const accents = {
  lime: "酸橙绿",
  cyan: "极光青",
  coral: "珊瑚红",
  violet: "星云紫",
  orange: "工业橙",
  glacier: "冰川青",
  mint: "荧光薄荷",
  blue: "深空电蓝",
};
const accentColors: Record<keyof typeof accents, string> = {
  lime: "#D4F542", cyan: "#38E8D5", coral: "#E85D4A", violet: "#9D7BFF",
  orange: "#FC8416", glacier: "#00C8E0", mint: "#4DF0B2", blue: "#4D8DFF",
};
const frames = { normal: "新拟物", silver: "拉丝银", black: "阳极氧化黑", neon: "霓虹微光", ice: "磨砂冰晶", titanium: "钛合金枪灰" };
const progress = { wave: "声波柱", pulse: "脉冲能量", aurora: "极光粒子液态", caliper: "游标卡尺", oscilloscope: "示波器脉冲", stars: "星轨点阵" };
const lyrics = { dots: "点阵手账纸", grid: "工程方格纸", scan: "硬件扫描线", clean: "纯净无纹", terrain: "地形等高线", stars: "星图十字标" };
const covers = { square: "方正专辑盒", vinyl: "黑胶唱片", cassette: "复古磁带舱", cd: "透明 CD 机", paper: "考察相纸" };
const options = { theme: themes, accent: accents, frame: frames, progress, lyrics, cover: covers };
const labels: Record<keyof typeof options, string> = { theme: "主题", accent: "强调色", frame: "封面外框", progress: "进度条", lyrics: "歌词底纹", cover: "封面样式" };

export interface Appearance {
  theme: keyof typeof themes;
  accent: keyof typeof accents;
  frame: keyof typeof frames;
  progress: keyof typeof progress;
  lyrics: keyof typeof lyrics;
  cover: keyof typeof covers;
  autoFallback: boolean;
  wallpaperBlur: number;
  wallpaperDim: number;
  ascii: AsciiSettings;
}

export const defaultAppearance: Appearance = {
  theme: "cool", accent: "lime", frame: "normal", progress: "wave",
  lyrics: "dots", cover: "square", autoFallback: true, wallpaperBlur: 16, wallpaperDim: 0.45, ascii: defaultAscii,
};

type VisualSettings = Pick<Appearance, keyof typeof options>;
const visualFields = Object.keys(options) as Array<keyof VisualSettings>;
const presets: { name: string; settings: VisualSettings }[] = [
  { name: "陶瓷白 · 声波", settings: { theme: "cool", accent: "lime", frame: "normal", progress: "wave", lyrics: "dots", cover: "square" } },
  { name: "石墨黑 · 声波", settings: { theme: "night", accent: "cyan", frame: "normal", progress: "wave", lyrics: "dots", cover: "square" } },
  { name: "冰川实验室", settings: { theme: "glacier", accent: "glacier", frame: "ice", progress: "caliper", lyrics: "terrain", cover: "cd" } },
  { name: "深空天文台", settings: { theme: "deep", accent: "cyan", frame: "titanium", progress: "stars", lyrics: "stars", cover: "paper" } },
  { name: "复古示波器", settings: { theme: "alpine", accent: "mint", frame: "black", progress: "oscilloscope", lyrics: "scan", cover: "cassette" } },
];

export function normalizeAppearance(saved: Partial<Appearance> | null): Appearance {
  const state = { ...defaultAppearance };
  for (const field of visualFields) {
    const value = saved?.[field];
    if (typeof value === "string" && Object.prototype.hasOwnProperty.call(options[field], value)) {
      Object.assign(state, { [field]: value });
    }
  }
  if (typeof saved?.autoFallback === "boolean") state.autoFallback = saved.autoFallback;
  state.ascii = readAsciiSettings(saved?.ascii);
  if (typeof saved?.wallpaperBlur === "number" && Number.isFinite(saved.wallpaperBlur)) state.wallpaperBlur = Math.max(0, Math.min(30, saved.wallpaperBlur));
  if (typeof saved?.wallpaperDim === "number" && Number.isFinite(saved.wallpaperDim)) state.wallpaperDim = Math.max(0.15, Math.min(0.85, saved.wallpaperDim));
  return state;
}

export function readAppearance(): Appearance {
  try {
    return normalizeAppearance(JSON.parse(localStorage.getItem(storageKeys.appearance) ?? "{}"));
  } catch {
    return defaultAppearance;
  }
}

export function appearanceStyle(appearance: Appearance): CSSProperties {
  return {
    "--fn-accent": accentColors[appearance.accent],
    "--fn-wallpaper-blur": appearance.wallpaperBlur + "px",
    "--fn-wallpaper-dim": appearance.wallpaperDim,
  } as CSSProperties;
}

interface SettingsProps {
  history: React.RefObject<RidgelineHistory>;
  value: Appearance;
  onChange: (next: Appearance) => void;
  wallpaper: AppearanceImage;
  asciiImage: AppearanceImage;
  track: Track | null;
  isPlaying: boolean;
  playbackProgress: number;
  lyrics: LyricLine[];
  activeLyricIndex: number;
  onSeek: (ms: number) => void;
  durationMs: number;
}

function SettingGroup({ title, summary, initialOpen, children }: {
  title: string;
  summary: string;
  initialOpen?: boolean;
  children: ReactNode;
}) {
  return (
    <details name="appearance-settings" open={initialOpen} className="fn-appearance-group neu-pressed rounded-2xl">
      <summary>
        <span>{title}</span>
        <span className="fn-appearance-summary text-neutral-500">{summary}</span>
        <ChevronDown className="fn-appearance-chevron" size={15} aria-hidden="true" />
      </summary>
      <div className="fn-appearance-group-body">{children}</div>
    </details>
  );
}

function Swatch({ colors }: { colors: [string, string] }) {
  return (
    <span className="fn-appearance-swatch" aria-hidden="true" style={{ backgroundColor: colors[0] }}>
      <span style={{ backgroundColor: colors[1] }} />
    </span>
  );
}

export function AppearanceSettings({ history, value, onChange, wallpaper, asciiImage, track, isPlaying, playbackProgress, lyrics, activeLyricIndex, onSeek, durationMs }: SettingsProps) {
  const [previewLyrics, setPreviewLyrics] = useState(false);
  const [sampleProgress, setSampleProgress] = useState(0.68);
  const fileInput = useRef<HTMLInputElement>(null);
  const asciiInput = useRef<HTMLInputElement>(null);
  const progress = track ? playbackProgress : sampleProgress;
  const activePreset = presets.find(({ settings }) => visualFields.every((field) => value[field] === settings[field]));
  const activeAsciiPreset = asciiPresets.find(({ settings }) => asciiFields.every((field) => value.ascii[field] === settings[field]));

  function renderSelect(field: "frame" | "progress" | "lyrics" | "cover") {
    return (
      <label className="space-y-1 text-xs font-medium">
        <span className="block">{labels[field]}</span>
        <select className="fn-input w-full" value={value[field]}
          onChange={(event) => onChange({ ...value, [field]: event.target.value })}>
          {Object.entries(options[field]).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
        </select>
      </label>
    );
  }

  return (
    <section className="neu-raised rounded-3xl p-5 space-y-4 overflow-y-auto">
      <div className="flex items-center justify-between">
        <h2 className="text-sm font-bold">外观与播放设置</h2>
        <button className="fn-button" onClick={() => onChange({
          ...defaultAppearance, autoFallback: value.autoFallback, wallpaperBlur: value.wallpaperBlur, wallpaperDim: value.wallpaperDim, ascii: value.ascii,
        })}>恢复默认样式</button>
      </div>
      <div className="fn-appearance-layout">
        <div className="flex flex-col gap-2.5 min-w-0">
          <SettingGroup title="出厂套装" summary={activePreset?.name ?? "自定义"} initialOpen>
            <div className="fn-appearance-choices">
              {presets.map((preset) => (
                <button type="button" className="fn-appearance-choice" key={preset.name}
                  aria-pressed={preset === activePreset} onClick={() => onChange({ ...value, ...preset.settings })}>
                  <Swatch colors={[themeSwatches[preset.settings.theme][0], accentColors[preset.settings.accent]]} />
                  {preset.name}
                </button>
              ))}
            </div>
          </SettingGroup>
          <SettingGroup title="主题与强调色" summary={themes[value.theme] + " · " + accents[value.accent]}>
            <div className="fn-appearance-choices" aria-label="底板主题" role="group">
              {(Object.keys(themes) as Appearance["theme"][]).map((theme) => (
                <button type="button" className="fn-appearance-choice" key={theme} aria-pressed={theme === value.theme}
                  onClick={() => onChange({ ...value, theme })}>
                  <Swatch colors={themeSwatches[theme]} />{themes[theme]}
                </button>
              ))}
            </div>
            <label className="mt-3 block space-y-1 text-xs font-medium">
              <span className="block">{labels.accent}</span>
              <select className="fn-input w-full" value={value.accent}
                onChange={(event) => onChange({ ...value, accent: event.target.value as Appearance["accent"] })}>
                {Object.entries(accents).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
              </select>
            </label>
          </SettingGroup>
          <SettingGroup title="边框与封面" summary={frames[value.frame] + " · " + covers[value.cover]}>
            <div className="grid grid-cols-2 gap-3">{renderSelect("frame")}{renderSelect("cover")}</div>
          </SettingGroup>
          <SettingGroup title="进度条与歌词" summary={options.progress[value.progress] + " · " + options.lyrics[value.lyrics]}>
            <div className="grid grid-cols-2 gap-3">{renderSelect("progress")}{renderSelect("lyrics")}</div>
          </SettingGroup>
          <SettingGroup title="屏幕视效 · ASCII" summary={activeAsciiPreset?.label ?? "自定义参数"}>
            <div className="relative mb-3 h-28 overflow-hidden rounded-xl" aria-label="ASCII 视效预览">
              <AsciiScreen imageUrl={asciiImage.url} isPlaying={isPlaying} settings={value.ascii} />
            </div>
            <div className="fn-appearance-choices mb-3" role="group" aria-label="ASCII 预设">
              {asciiPresets.map((preset) => (
                <button type="button" className="fn-appearance-choice" key={preset.label} aria-pressed={preset === activeAsciiPreset}
                  onClick={() => onChange({ ...value, ascii: { ...value.ascii, ...preset.settings } })}>{preset.label}</button>
              ))}
            </div>
            <label className="block space-y-1 text-xs font-medium">
              <span className="block">动态模式</span>
              <select className="fn-input w-full" value={value.ascii.mode}
                onChange={(event) => onChange({ ...value, ascii: { ...value.ascii, mode: event.target.value as AsciiSettings["mode"] } })}>
                {Object.entries(asciiModes).map(([mode, label]) => <option key={mode} value={mode}>{label}</option>)}
              </select>
            </label>
            {value.ascii.mode === "ambient" && <p className="mt-2 text-xs text-neutral-500">暂停和待机时保留轻微流动。</p>}
            <div className="my-3 grid gap-2">
              {asciiFields.map((field) => {
                const { label, min, max, step } = asciiTuning[field];
                return (
                  <label key={field} className="grid gap-1 text-xs">
                    <span className="flex justify-between">{label}<span>{field === "density" ? value.ascii[field] : `${Math.round(value.ascii[field] * 100)}%`}</span></span>
                    <input type="range" aria-label={label} min={min} max={max} step={step} value={value.ascii[field]}
                      onChange={(event) => onChange({ ...value, ascii: { ...value.ascii, [field]: event.currentTarget.valueAsNumber } })} />
                  </label>
                );
              })}
            </div>
            <div className="mt-2 flex flex-wrap items-center gap-2">
              <input ref={asciiInput} type="file" hidden accept="image/jpeg,image/png,image/webp" aria-label="选择 ASCII 图片"
                onChange={(event) => {
                  const file = event.currentTarget.files?.[0];
                  event.currentTarget.value = "";
                  if (file) void asciiImage.change(file);
                }} />
              {asciiImage.url && <img src={asciiImage.url} alt="" className="h-9 w-12 rounded-md object-cover" />}
              <button type="button" className="fn-button" disabled={asciiImage.busy} onClick={() => asciiInput.current?.click()}>
                <ImagePlus size={14} />{asciiImage.url ? "更换 ASCII 图片" : "选择 ASCII 图片"}
              </button>
              {asciiImage.url && (
                <button type="button" className="fn-button" disabled={asciiImage.busy} onClick={() => void asciiImage.change(null)}>恢复默认底图</button>
              )}
            </div>
            {asciiImage.error && <p role="alert" className="mt-2 text-xs text-coralSignal">{asciiImage.error}</p>}
          </SettingGroup>
          <SettingGroup title="全局背景图" summary={wallpaper.url ? "已启用" : "默认底板"}>
            <div className="flex flex-wrap items-center gap-2">
              <input ref={fileInput} type="file" hidden accept="image/jpeg,image/png,image/webp" aria-label="选择背景图片"
                onChange={(event) => {
                  const file = event.currentTarget.files?.[0];
                  event.currentTarget.value = "";
                  if (file) void wallpaper.change(file);
                }} />
              {wallpaper.url && <img src={wallpaper.url} alt="" className="h-9 w-12 rounded-md object-cover" />}
              <button type="button" className="fn-button" disabled={wallpaper.busy} onClick={() => fileInput.current?.click()}>
                <ImagePlus size={14} />{wallpaper.url ? "更换图片" : "选择图片"}
              </button>
              {wallpaper.url && (
                <button type="button" className="fn-button" disabled={wallpaper.busy} onClick={() => void wallpaper.change(null)}>恢复默认背景</button>
              )}
            </div>
            {wallpaper.error && <p role="alert" className="mt-2 text-xs text-coralSignal">{wallpaper.error}</p>}
            {wallpaper.url && (
              <div className="mt-3 grid gap-3">
                <label className="grid gap-1 text-xs">
                  <span className="flex justify-between">模糊度 <span>{value.wallpaperBlur} px</span></span>
                  <input type="range" min={0} max={30} step={1} value={value.wallpaperBlur} aria-label="模糊度"
                    onChange={(event) => onChange({ ...value, wallpaperBlur: event.target.valueAsNumber })} />
                </label>
                <label className="grid gap-1 text-xs">
                  <span className="flex justify-between">雾面遮罩 <span>{Math.round(value.wallpaperDim * 100)}%</span></span>
                  <input type="range" min={0.15} max={0.85} step={0.01} value={value.wallpaperDim} aria-label="雾面遮罩"
                    onChange={(event) => onChange({ ...value, wallpaperDim: event.target.valueAsNumber })} />
                </label>
              </div>
            )}
          </SettingGroup>
          <label className="flex items-center gap-2 px-1 pt-2 text-xs">
            <input type="checkbox" className="accent-[var(--fn-accent)]" checked={value.autoFallback}
              onChange={(event) => onChange({ ...value, autoFallback: event.target.checked })} />
            网易云或 QQ 音乐无法播放时尝试 B 站同名音源
          </label>
        </div>
        <div className="fn-appearance-preview neu-pressed rounded-2xl p-4 flex flex-col gap-2 min-w-0">
          <div className="flex items-center justify-between">
            <h3 className="text-xs font-semibold">实时预览</h3>
            <button type="button" className="fn-button" aria-pressed={previewLyrics} onClick={() => setPreviewLyrics((show) => !show)}>
              {previewLyrics ? "显示封面" : "显示歌词"}
            </button>
          </div>
          <div className="fn-preview-view">
            {previewLyrics ? (
              <LyricsPanel lyrics={lyrics} activeIndex={activeLyricIndex} isPlaying={isPlaying} onSeek={onSeek} />
            ) : (
              <PlayerArtwork track={track} cover={value.cover} progress={progress} />
            )}
          </div>
          <div className="aurora-bar rounded-xl px-3">
            <PlayerProgress history={history} durationMs={track ? durationMs : 0} appearance={value} seedKey={track?.id ?? "preview"} progress={progress} isPlaying={isPlaying}
              onSeek={(next) => track ? onSeek(next * durationMs) : setSampleProgress(next)} />
          </div>
        </div>
      </div>
    </section>
  );
}

const markCounts = { pulse: 28, caliper: 41, stars: 34 };
type MarkStyle = keyof typeof markCounts;

function ProgressMarks({ style, seedKey, progress }: { style: MarkStyle; seedKey: string; progress: number }) {
  const marks = useMemo(() => {
    let seed = 0;
    for (let index = 0; index < seedKey.length; index++) seed = Math.imul(seed, 31) + seedKey.charCodeAt(index) | 0;
    return Array.from({ length: markCounts[style] }, (_, index) => {
      const sample = Math.abs(Math.imul(seed || 1, (index + 7) * 31) % 100) / 100;
      return {
        position: (index + (style === "pulse" ? 0.5 : 0)) / (markCounts[style] - (style === "pulse" ? 0 : 1)),
        height: 22 + sample * 72,
        delay: style === "pulse" ? (index - markCounts.pulse) * 0.062 : -index * 0.18,
      };
    });
  }, [seedKey, style]);

  return (
    <span className="fn-progress-marks">
      {marks.map(({ position, height, delay }, index) => {
        return (
          <span className="fn-progress-mark" key={index}
            data-major={index % 5 === 0}
            data-passed={progress > 0 && position <= progress}
            style={{
              "--fn-mark-height": height + "%",
              "--fn-mark-delay": delay + "s",
              left: position * 100 + "%",
            } as CSSProperties} />
        );
      })}
    </span>
  );
}

interface ProgressProps {
  durationMs: number;
  history?: React.RefObject<RidgelineHistory>;
  appearance: Appearance;
  seedKey: string;
  progress: number;
  isPlaying: boolean;
  onSeek: (part: number) => void;
}

export function PlayerProgress({ appearance, seedKey, progress, isPlaying, onSeek, durationMs, history }: ProgressProps) {
  const value = Math.max(0, Math.min(1, progress));
  const [hover, setHover] = useState<number | null>(null);
  const accent = accentColors[appearance.accent];
  return (
    <div className="fn-player-progress" data-style={appearance.progress} onClick={event => event.stopPropagation()}
      onPointerMove={event => {
        const { left, width } = event.currentTarget.getBoundingClientRect();
        setHover(Math.max(0, Math.min(1, (event.clientX - left - 8) / Math.max(1, width - 16))));
      }}
      onPointerLeave={() => setHover(null)}>
      {appearance.progress === "wave" ? (
        <WaveProgress key={seedKey + ":" + appearance.theme} progress={value} isPlaying={isPlaying} history={history} accent={accent} />
      ) : appearance.progress === "aurora" ? (
        <RidgelineProgress seedKey={seedKey} progress={value} isPlaying={isPlaying} accent={accent} />
      ) : appearance.progress === "oscilloscope" ? (
        <OscilloscopeProgress key={seedKey} progress={value} isPlaying={isPlaying} accent={accent} />
      ) : (
        <span className="fn-progress-track" aria-hidden="true">
          <ProgressMarks style={appearance.progress} seedKey={seedKey} progress={value} />
          {appearance.progress === "caliper" && <span className="fn-caliper-fill" style={{ width: 100 * value + "%" }} />}
          <span className="fn-progress-pointer" style={{ left: 100 * value + "%" }} />
        </span>
      )}
      {hover !== null && durationMs > 0 && (
        <span aria-hidden="true" className="fn-seek-hint" style={{ left: `calc(${hover * 100}% + ${8 - hover * 16}px)` }}>
          {formatMs(hover * durationMs)}
        </span>
      )}
      <input className="fn-progress-input" type="range" min={0} max={1000} value={Math.round(value * 1000)}
        aria-label="播放进度" aria-valuetext={durationMs ? formatMs(value * durationMs) : Math.round(value * 100) + "%"}
        onChange={(event) => onSeek(Number(event.target.value) / 1000)} />
    </div>
  );
}
