import { useEffect, useState } from "react";
import { ArrowLeft, Maximize2, Minimize2, Pause, Play, SkipBack, SkipForward } from "lucide-react";
import type { AsciiSettings } from "../asciiSettings";
import { formatMs, type Track } from "../types";
import { AsciiScreen } from "./AsciiScreen";
import { DotMatrixTime } from "./DotMatrixTime";

const timeFormat = new Intl.DateTimeFormat("zh-CN", { hour: "2-digit", minute: "2-digit", second: "2-digit", hourCycle: "h23" });
const dateFormat = new Intl.DateTimeFormat("zh-CN", { month: "long", day: "numeric", weekday: "long" });

function DeskClock() {
  const [now, setNow] = useState(() => new Date());
  useEffect(() => {
    const update = () => { if (!document.hidden) setNow(new Date()); };
    const timer = window.setInterval(update, 1000);
    document.addEventListener("visibilitychange", update);
    return () => {
      window.clearInterval(timer);
      document.removeEventListener("visibilitychange", update);
    };
  }, []);

  return (
    <div className="min-w-0">
      <p className="fn-desk-date">{dateFormat.format(now)}</p>
      <time className="fn-desk-clock" dateTime={now.toISOString()}><DotMatrixTime value={timeFormat.format(now)} /></time>
    </div>
  );
}

interface DeskModeProps {
  track: Track | null;
  imageUrl: string | null;
  settings: AsciiSettings;
  compact: boolean;
  immersive: boolean;
  windowChanging: boolean;
  error: string;
  isPlaying: boolean;
  positionMs: number;
  durationMs: number;
  currentLyric?: string;
  nextLyric?: string;
  onRestore: () => void;
  onPlayer: () => void;
  onResize: () => void;
  onImmersive: (enabled: boolean) => void;
  onPrevious: () => void;
  onToggle: () => void;
  onNext: () => void;
  onSeek: (ms: number) => void;
}

export function DeskMode({ track, imageUrl, settings, compact, immersive, windowChanging, error, isPlaying, positionMs, durationMs,
  currentLyric, nextLyric, onRestore, onPlayer, onResize, onImmersive, onPrevious, onToggle, onNext, onSeek }: DeskModeProps) {
  return (
    <section className="fn-desk" data-compact={compact} data-immersive={immersive}
      aria-label={immersive ? "沉浸桌搭，按 Escape 或双击退出" : "桌搭模式"}
      onDoubleClick={immersive ? () => onImmersive(false) : undefined}>
      <AsciiScreen imageUrl={imageUrl} isPlaying={isPlaying} settings={settings} />
      <div className="fn-desk-content">
        <div className="fn-desk-toolbar">
          <button type="button" className="fn-desk-key" onClick={onRestore} disabled={windowChanging}><ArrowLeft size={16} />返回主窗口</button>
          <button type="button" className="fn-desk-key" onClick={onPlayer} disabled={windowChanging}>迷你播控</button>
          <button type="button" className="fn-desk-key" onClick={() => onImmersive(true)} disabled={windowChanging}
            title="按 Esc 或双击画面退出沉浸">沉浸</button>
          <button type="button" className="fn-desk-key" onClick={onResize} disabled={windowChanging}>
            {compact ? <><Maximize2 size={16} />放大桌搭</> : <><Minimize2 size={16} />缩回小窗</>}
          </button>
        </div>

        <div className="fn-desk-main">
          <DeskClock />
          <div className="fn-desk-now-playing">
            <p className="fn-desk-track">
              <span className="fn-desk-led" data-playing={isPlaying} aria-hidden="true" />
              <span className="truncate">{track ? `${track.title} · ${track.artist}` : "等待播放"}</span>
            </p>
            {currentLyric && <p className="fn-desk-current-lyric">{currentLyric}</p>}
            {nextLyric && <p className="fn-desk-next-lyric">{nextLyric}</p>}
          </div>
        </div>

        <div className="fn-desk-controls">
          <div className="flex items-center gap-3">
            <DotMatrixTime value={formatMs(positionMs)} />
            <input type="range" aria-label="播放进度" className="min-w-0 flex-1 accent-[var(--fn-accent)]"
              min={0} max={durationMs || 1} value={Math.min(positionMs, durationMs)}
              disabled={durationMs <= 0} onChange={(event) => onSeek(event.currentTarget.valueAsNumber)} />
            <DotMatrixTime value={formatMs(durationMs)} />
          </div>
          <div className="flex items-center justify-center gap-3">
            <button type="button" className="fn-desk-key" aria-label="上一首" disabled={!track} onClick={onPrevious}>
              <SkipBack size={18} />
            </button>
            <button type="button" className="fn-desk-key fn-desk-play" aria-label={isPlaying ? "暂停" : "播放"}
              disabled={!track} onClick={onToggle}>
              {isPlaying ? <Pause size={22} /> : <Play size={22} />}
            </button>
            <button type="button" className="fn-desk-key" aria-label="下一首" disabled={!track} onClick={onNext}>
              <SkipForward size={18} />
            </button>
          </div>
          {error && <p role="alert" className="truncate text-xs text-coralSignal" title={error}>{error}</p>}
        </div>
      </div>
    </section>
  );
}
