import { useEffect, useState } from "react";
import { ArrowLeft, AudioLines, Pause, Play, SkipBack, SkipForward } from "lucide-react";
import { formatMs, type Track } from "../types";
import { AsciiScreen } from "./AsciiScreen";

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
      <time className="fn-desk-clock" dateTime={now.toISOString()}>{timeFormat.format(now)}</time>
    </div>
  );
}

interface DeskModeProps {
  track: Track | null;
  imageUrl: string | null;
  isPlaying: boolean;
  positionMs: number;
  durationMs: number;
  currentLyric?: string;
  nextLyric?: string;
  onClose: () => void;
  onOpenRidgeline: () => void;
  onPrevious: () => void;
  onToggle: () => void;
  onNext: () => void;
  onSeek: (ms: number) => void;
}

export function DeskMode({ track, imageUrl, isPlaying, positionMs, durationMs, currentLyric, nextLyric,
  onClose, onOpenRidgeline, onPrevious, onToggle, onNext, onSeek }: DeskModeProps) {
  return (
    <section className="fn-desk" aria-label="桌搭模式">
      <AsciiScreen imageUrl={imageUrl} isPlaying={isPlaying} />
      <div className="fn-desk-content">
        <div className="fn-desk-toolbar">
          <button type="button" className="fn-desk-key" onClick={onClose}><ArrowLeft size={16} />返回控制台</button>
          <button type="button" className="fn-desk-key" onClick={onOpenRidgeline} disabled={!track}>
            <AudioLines size={16} />山脊监听台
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
            <span className="font-mono text-xs tabular-nums">{formatMs(positionMs)}</span>
            <input type="range" aria-label="播放进度" className="min-w-0 flex-1 accent-[var(--fn-accent)]"
              min={0} max={durationMs || 1} value={Math.min(positionMs, durationMs)}
              disabled={durationMs <= 0} onChange={(event) => onSeek(event.currentTarget.valueAsNumber)} />
            <span className="font-mono text-xs tabular-nums">{formatMs(durationMs)}</span>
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
        </div>
      </div>
    </section>
  );
}
