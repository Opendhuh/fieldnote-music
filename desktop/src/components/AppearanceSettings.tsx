import type { CSSProperties } from "react";
import { RidgelineProgress } from "./RidgelineProgress";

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

export function AppearanceSettings({ value, onChange }: { value: Appearance; onChange: (next: Appearance) => void }) {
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
      <label className="flex items-center gap-2 text-sm">
        <input type="checkbox" className="accent-[var(--fn-accent)]" checked={value.autoFallback}
          onChange={(event) => onChange({ ...value, autoFallback: event.target.checked })} />
        网易云或 QQ 音乐无法播放时尝试 B 站同名音源
      </label>
    </section>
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
    <div className="relative h-11 flex items-center" onClick={(event) => event.stopPropagation()}>
      <div className="fn-progress-track" data-style={appearance.progress} aria-hidden="true">
        <div className="fn-progress-fill" style={{ width: (100 * value) + "%" }} />
      </div>
      <input className="fn-progress-input" type="range" min={0} max={1000} value={Math.round(value * 1000)}
        aria-label="播放进度" aria-valuetext={Math.round(value * 100) + "%"}
        onChange={(event) => onSeek(Number(event.target.value) / 1000)} />
    </div>
  );
}
