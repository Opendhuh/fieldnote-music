import React, { useEffect, useRef } from "react";
import { ArrowLeft, Play, Pause, SkipBack, SkipForward, BookmarkPlus, Repeat } from "lucide-react";
import { LyricLine, Track, formatMs } from "../types";
import { RIDGELINE_BINS, ridgelineBin, type RidgelineHistory } from "../ridgelineHistory";
import type { Appearance } from "./AppearanceSettings";
import { PlayerArtwork } from "./PlayerArtwork";
import { LyricsPanel } from "./LyricsPanel";

interface Props {
  track: Track;
  cover: Appearance["cover"];
  isPlaying: boolean;
  positionMs: number;
  durationMs: number;
  lyrics: LyricLine[];
  activeLyricIdx: number;
  ridgelineRef: React.RefObject<RidgelineHistory>;
  onClose: () => void;
  onTogglePlay: () => void;
  onPrev: () => void;
  onNext: () => void;
  onSeek: (ms: number) => void;
  onSliceLyric: (lyricText: string, ms: number) => void;
}

const BAND_LABELS = ["SUB", "BASS", "MID", "HIGH-M", "TREBLE"];

export function SpectralRidgeline({ trackId, isPlaying, progress, ridgelineRef, compact = false, onSeek }: {
  trackId?: string;
  isPlaying: boolean;
  progress: number;
  ridgelineRef: React.RefObject<RidgelineHistory>;
  compact?: boolean;
  onSeek?: (fraction: number) => void;
}) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const leftPad = compact ? 32 : 42;
  const rightPad = 10;

  useEffect(() => {
    const canvas = canvasRef.current;
    const ctx = canvas?.getContext("2d");
    if (!canvas || !ctx) return;
    const style = getComputedStyle(canvas);
    const ink = style.color;
    const accent = style.getPropertyValue("--fn-accent").trim() || "#D4F542";
    let width = 0;
    let height = 0;
    let dpr = 1;
    let rafId = 0;

    const draw = () => {
      const terrain = ridgelineRef.current;
      if (!terrain || width < 1 || height < 1) return;

      const bucketIdx = ridgelineBin(progress);

      ctx.save();
      ctx.scale(dpr, dpr);
      const w = width;
      const h = height;
      ctx.clearRect(0, 0, w, h);

      const plotW = Math.max(1, w - leftPad - rightPad);
      const cursorX = leftPad + progress * plotW;
      const topPad = compact ? 6 : 20;
      const bottomPad = compact ? 10 : 24;
      const rowStep = Math.max(1, (h - topPad - bottomPad) / 5);

      for (let t = 0; t < 5; t++) {
        const baseY = topPad + (t + 0.85) * rowStep;
        const arr = terrain[t];

        // Band label on the left
        ctx.font = `${compact ? 8 : 10}px 'Share Tech Mono', monospace`;
        ctx.fillStyle = ink;
        ctx.globalAlpha = 0.68;
        ctx.fillText(BAND_LABELS[t], 4, baseY - 2);

        // Unplayed mechanical baseline to the right
        ctx.beginPath();
        ctx.moveTo(leftPad, baseY);
        ctx.lineTo(leftPad + plotW, baseY);
        ctx.strokeStyle = ink;
        ctx.globalAlpha = 0.22;
        ctx.lineWidth = 1;
        ctx.stroke();
        ctx.globalAlpha = 1;

        // Recorded seismograph ridgeline up to bucketIdx
        if (bucketIdx > 0 || arr[0] > 0) {
          ctx.beginPath();
          ctx.moveTo(leftPad, baseY);
          for (let i = 0; i <= bucketIdx; i++) {
            const x = leftPad + (i / (RIDGELINE_BINS - 1)) * plotW;
            const prev = arr[Math.max(0, i - 1)];
            const curr = arr[i];
            const next = arr[Math.min(RIDGELINE_BINS - 1, i + 1)];
            const smoothed = prev * 0.25 + curr * 0.5 + next * 0.25;
            const y = baseY - smoothed * (rowStep * 0.82);
            ctx.lineTo(x, y);
          }

          // Subtle paper-ink fill under the ridgeline
          ctx.save();
          ctx.lineTo(cursorX, baseY);
          ctx.closePath();
          ctx.fillStyle = ink;
          ctx.globalAlpha = 0.12;
          ctx.fill();
          ctx.restore();

          // Crisp mechanical ink stroke
          ctx.strokeStyle = ink;
          ctx.lineWidth = compact ? 1.2 : 1.65;
          ctx.stroke();

          // Live stylus contact point on the needle
          const liveVal = arr[bucketIdx];
          const liveY = baseY - liveVal * (rowStep * 0.82);
          ctx.beginPath();
          ctx.arc(cursorX, liveY, compact ? 1.4 : 2.3, 0, Math.PI * 2);
          ctx.fillStyle = ink;
          ctx.fill();
        }
      }

      // Vertical mechanical playhead needle
      ctx.beginPath();
      ctx.moveTo(cursorX, compact ? 4 : 8);
      ctx.lineTo(cursorX, h - (compact ? 6 : 10));
      ctx.strokeStyle = ink;
      ctx.lineWidth = compact ? 1 : 1.4;
      ctx.stroke();

      // Lime indicator dot at needle bottom
      ctx.beginPath();
      ctx.arc(cursorX, h - (compact ? 6 : 10), compact ? 2.8 : 4.8, 0, Math.PI * 2);
      ctx.fillStyle = accent;
      ctx.strokeStyle = ink;
      ctx.lineWidth = 1.4;
      ctx.fill();
      ctx.stroke();

      ctx.restore();
    };

    const tick = () => {
      if (document.hidden) return;
      draw();
      rafId = requestAnimationFrame(tick);
    };
    const redraw = () => {
      cancelAnimationFrame(rafId);
      if (document.hidden) return;
      ({ width, height } = canvas.getBoundingClientRect());
      dpr = Math.min(window.devicePixelRatio || 1, 2);
      const tw = Math.max(1, Math.round(width * dpr));
      const th = Math.max(1, Math.round(height * dpr));
      if (canvas.width !== tw || canvas.height !== th) {
        canvas.width = tw;
        canvas.height = th;
      }
      draw();
      if (isPlaying) rafId = requestAnimationFrame(tick);
    };
    const observer = new ResizeObserver(redraw);
    observer.observe(canvas);
    document.addEventListener("visibilitychange", redraw);
    redraw();
    return () => {
      observer.disconnect();
      document.removeEventListener("visibilitychange", redraw);
      cancelAnimationFrame(rafId);
    };
  }, [trackId, isPlaying, progress, ridgelineRef, compact, leftPad]);

  return <canvas ref={canvasRef}
    aria-hidden={compact || undefined}
    aria-label={compact ? undefined : "五频段山脊波形"}
    onClick={onSeek && ((event) => {
      const rect = event.currentTarget.getBoundingClientRect();
      const plotW = Math.max(1, rect.width - leftPad - rightPad);
      onSeek(Math.max(0, Math.min(1, (event.clientX - rect.left - leftPad) / plotW)));
    })}
    className={compact ? "absolute inset-0 h-full w-full" : "w-full flex-1 cursor-pointer min-h-[180px]"} />;
}

export const SpectralMonitor: React.FC<Props> = ({
  track, cover, isPlaying, positionMs, durationMs, lyrics, activeLyricIdx, ridgelineRef,
  onClose, onTogglePlay, onPrev, onNext, onSeek, onSliceLyric,
}) => {
  const progress = durationMs > 0 ? Math.max(0, Math.min(1, positionMs / durationMs)) : 0;

  const activeLyric = activeLyricIdx >= 0 ? lyrics[activeLyricIdx]?.text : "";

  return (
    <div className="flex-1 flex flex-col gap-4 min-h-0">
      {/* Top Bar */}
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-3">
          <button
            onClick={onClose}
            className="neu-raised-sm px-4 py-2 rounded-full text-xs font-semibold flex items-center gap-1.5 hover:opacity-80"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            返回控制台
          </button>
          <span className="font-mono text-xs text-neutral-500">
            NOW PLAYING · LIVE 5-BAND FFT SEISMOGRAPH
          </span>
        </div>
        <div className="flex items-center gap-2.5">
          <span className="neu-pressed px-3.5 py-1.5 rounded-full font-mono text-xs text-neutral-700">
            音源: {track.source} ({track.quality_tag})
          </span>
          <span className="neu-raised-sm px-3.5 py-1.5 rounded-full text-xs font-medium flex items-center gap-1.5">
            <Repeat className="w-3.5 h-3.5 text-lime-600" />
            实时刻录
          </span>
        </div>
      </div>

      {/* Main 2-Column Monitor */}
      <div className="flex-1 flex gap-4 min-h-0">
        {/* Left: 5-Track Real FFT Seismograph Card */}
        <div className="flex-[1.35] neu-raised rounded-3xl p-6 flex flex-col justify-between min-h-0">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-4 min-w-0">
              <div className="w-20 h-20 rounded-2xl shrink-0">
                <PlayerArtwork track={track} cover={cover} progress={progress} />
              </div>
              <div className="min-w-0">
                <h2 className="text-xl font-extrabold truncate">{track.title}</h2>
                <p className="font-mono text-xs text-neutral-500 mt-1 truncate">
                  {track.artist} · {track.source} · {track.quality_tag}
                </p>
              </div>
            </div>
            <span className="neu-pressed px-3 py-1.5 rounded-full font-mono text-xs font-semibold">
              {formatMs(positionMs)} / {formatMs(durationMs)}
            </span>
          </div>

          <div className="flex-1 my-4 flex flex-col justify-center min-h-0">
            <div className="flex items-center justify-between mb-1">
              <span className="font-mono text-[10px] text-neutral-400">
                AUDIO SPECTRAL // REAL-TIME 5-BAND FFT RIDGELINE
              </span>
              <span className="font-mono text-[10px] bg-charcoal text-limeSignal px-2 py-0.5 rounded-full">
                ● {formatMs(positionMs)}
              </span>
            </div>
            <SpectralRidgeline trackId={track.id} isPlaying={isPlaying} progress={progress} ridgelineRef={ridgelineRef}
              onSeek={(fraction) => onSeek(fraction * durationMs)} />
          </div>

          <div className="neu-pressed dot-matrix rounded-2xl px-5 py-3 flex items-center justify-between">
            <div className="flex items-center gap-3">
              <button onClick={onPrev} className="neu-raised-sm w-10 h-10 rounded-full flex items-center justify-center">
                <SkipBack className="w-4 h-4" />
              </button>
              <button
                onClick={onTogglePlay}
                aria-label={isPlaying ? "暂停" : "播放"}
                className="fn-play-control w-12 h-12 rounded-full bg-charcoal text-limeSignal flex items-center justify-center shadow-md"
              >
                {isPlaying ? <Pause className="w-5 h-5" /> : <Play className="w-5 h-5 ml-0.5" />}
              </button>
              <button onClick={onNext} className="neu-raised-sm w-10 h-10 rounded-full flex items-center justify-center">
                <SkipForward className="w-4 h-4" />
              </button>
              <button
                onClick={() => onSeek(Math.min(durationMs, positionMs + 15000))}
                className="neu-raised-sm px-3.5 py-2 rounded-full font-mono text-xs font-semibold"
              >
                +15s
              </button>
              <button
                onClick={() => onSliceLyric(activeLyric || `标记了 ${formatMs(positionMs)} 的旋律`, positionMs)}
                className="neu-raised-sm px-4 py-2 rounded-full text-xs font-semibold flex items-center gap-1.5 hover:bg-charcoal hover:text-white transition"
              >
                <BookmarkPlus className="w-3.5 h-3.5" />
                提取当前歌词切片
              </button>
            </div>
            <span className="font-mono text-xs text-neutral-600 flex items-center gap-1.5">
              <span className="w-2 h-2 rounded-full bg-limeSignal inline-block" />
              {track.source} LIVE FFT
            </span>
          </div>
        </div>

        {/* Right: Synchronized Dot-Matrix Lyrics */}
        <div className="flex-1 neu-raised rounded-3xl p-6 flex flex-col min-h-0">
          <div className="flex items-center justify-between mb-3">
            <span className="font-mono text-xs text-neutral-500">实时滚动歌词 · SYNCHRONIZED LYRICS</span>
          </div>
          <LyricsPanel lyrics={lyrics} activeIndex={activeLyricIdx} isPlaying={isPlaying} onSeek={onSeek} onSlice={onSliceLyric} />
        </div>
      </div>
    </div>
  );
};
