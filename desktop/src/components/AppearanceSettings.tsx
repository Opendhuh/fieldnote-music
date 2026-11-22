import { useMemo, useState, type CSSProperties } from "react";
import { RidgelineProgress } from "./RidgelineProgress";
import { OscilloscopeProgress } from "./OscilloscopeProgress";
import { PlayerArtwork } from "./PlayerArtwork";
import { LyricsPanel } from "./LyricsPanel";
import type { LyricLine, Track } from "../types";

const themes = {
  cool: "冷灰仪表",
  night: "暗夜控制台",
  paper: "暖纸手账",
  orange: "工业灰橙",
  glacier: "冰川白",
  deep: "深海星空",
  alpine: "翡翠溪流",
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
}

export const defaultAppearance: Appearance = {
  theme: "cool", accent: "lime", frame: "normal", progress: "aurora",
  lyrics: "dots", cover: "square", autoFallback: true,
};

export function readAppearance(): Appearance {
  try {
    const saved = JSON.parse(localStorage.getItem("fn_appearance") ?? "{}");
    const state = { ...defaultAppearance };
    for (const field of Object.keys(options) as Array<keyof typeof options>) {
      const value = saved?.[field];
      if (typeof value === "string" && Object.prototype.hasOwnProperty.call(options[field], value)) {
        Object.assign(state, { [field]: value });
      }
    }
    if (typeof saved?.autoFallback === "boolean") state.autoFallback = saved.autoFallback;
    return state;
  } catch {
    return defaultAppearance;
  }
}

export function appearanceStyle(appearance: Appearance): CSSProperties {
  return { "--fn-accent": accentColors[appearance.accent] } as CSSProperties;
}

interface SettingsProps {
  value: Appearance;
  onChange: (next: Appearance) => void;
  track: Track | null;
  isPlaying: boolean;
  playbackProgress: number;
  lyrics: LyricLine[];
  activeLyricIndex: number;
  onSeek: (ms: number) => void;
  durationMs: number;
}

export function AppearanceSettings({ value, onChange, track, isPlaying, playbackProgress, lyrics, activeLyricIndex, onSeek, durationMs }: SettingsProps) {
  const [previewLyrics, setPreviewLyrics] = useState(false);
  const [sampleProgress, setSampleProgress] = useState(0.68);
  const progress = track ? playbackProgress : sampleProgress;
  return (
    <section className="neu-raised rounded-3xl p-5 space-y-4 overflow-y-auto">
      <div className="flex items-center justify-between">
        <h2 className="text-sm font-bold">外观与播放设置</h2>
        <button className="fn-button" onClick={() => onChange(defaultAppearance)}>恢复默认</button>
      </div>
      <div className="grid grid-cols-2 gap-4">
        {(Object.keys(options) as Array<keyof typeof options>).map((field) => (
          <label key={field} className="space-y-1 text-xs font-medium">
            <span className="block">{labels[field]}</span>
            <select className="fn-input w-full" value={value[field]}
              onChange={(event) => onChange({ ...value, [field]: event.target.value })}>
              {Object.entries(options[field]).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
            </select>
          </label>
        ))}
      </div>
      <div className="fn-appearance-preview neu-pressed rounded-2xl p-4 flex flex-col gap-2">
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
          <PlayerProgress appearance={value} seedKey={track?.id ?? "preview"} progress={progress} isPlaying={isPlaying}
            onSeek={(next) => track ? onSeek(next * durationMs) : setSampleProgress(next)} />
        </div>
      </div>
      <label className="flex items-center gap-2 text-sm">
        <input type="checkbox" className="accent-[var(--fn-accent)]" checked={value.autoFallback}
          onChange={(event) => onChange({ ...value, autoFallback: event.target.checked })} />
        网易云或 QQ 音乐无法播放时尝试 B 站同名音源
      </label>
    </section>
  );
}

const markCounts = { wave: 52, pulse: 28, caliper: 41, stars: 34 };
type MarkStyle = keyof typeof markCounts;

function ProgressMarks({ style, seedKey, progress }: { style: MarkStyle; seedKey: string; progress: number }) {
  const marks = useMemo(() => {
    let seed = 0;
    for (let index = 0; index < seedKey.length; index++) seed = Math.imul(seed, 31) + seedKey.charCodeAt(index) | 0;
    return Array.from({ length: markCounts[style] }, (_, index) => {
      const sample = Math.abs(Math.imul(seed || 1, (index + 7) * 31) % 100) / 100;
      return {
        position: (index + (style === "wave" || style === "pulse" ? 0.5 : 0)) / (markCounts[style] - (style === "wave" || style === "pulse" ? 0 : 1)),
        height: 22 + sample * 72,
        delay: style === "pulse" ? (index - markCounts.pulse) * 0.062 : -index * 0.18,
      };
    });
  }, [seedKey, style]);

  return (
    <span className="fn-progress-marks">
      {marks.map(({ position, height, delay }, index) => {
        const boost = Math.max(0, 1 - Math.abs(position - progress) * markCounts.wave / 5);
        return (
          <span className="fn-progress-mark" key={index}
            data-major={index % 5 === 0}
            data-passed={progress > 0 && position <= progress}
            data-near={style === "wave" && boost > 0}
            style={{
              "--fn-mark-height": height + "%",
              "--fn-mark-delay": delay + "s",
              "--fn-mark-boost": boost,
              left: position * 100 + "%",
            } as CSSProperties} />
        );
      })}
    </span>
  );
}

interface ProgressProps {
  appearance: Appearance;
  seedKey: string;
  progress: number;
  isPlaying: boolean;
  onSeek: (part: number) => void;
}

export function PlayerProgress({ appearance, seedKey, progress, isPlaying, onSeek }: ProgressProps) {
  const value = Math.max(0, Math.min(1, progress));
  if (appearance.progress === "aurora") {
    return <RidgelineProgress seedKey={seedKey} progress={value} isPlaying={isPlaying} onSeek={onSeek} accent={accentColors[appearance.accent]} />;
  }
  return (
    <div className="fn-player-progress" data-style={appearance.progress} onClick={(event) => event.stopPropagation()}>
      {appearance.progress === "oscilloscope" ? (
        <OscilloscopeProgress key={seedKey} progress={value} isPlaying={isPlaying} accent={accentColors[appearance.accent]} />
      ) : (
        <span className="fn-progress-track" aria-hidden="true">
          <ProgressMarks style={appearance.progress} seedKey={seedKey} progress={value} />
          {appearance.progress === "caliper" && <span className="fn-caliper-fill" style={{ width: 100 * value + "%" }} />}
          <span className="fn-progress-pointer" style={{ left: 100 * value + "%" }} />
        </span>
      )}
      <input className="fn-progress-input" type="range" min={0} max={1000} value={Math.round(value * 1000)}
        aria-label="播放进度" aria-valuetext={Math.round(value * 100) + "%"}
        onChange={(event) => onSeek(Number(event.target.value) / 1000)} />
    </div>
  );
}
