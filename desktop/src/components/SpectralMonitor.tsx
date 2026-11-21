import React, { useEffect, useRef } from "react";
import { ArrowLeft, Play, Pause, SkipBack, SkipForward, BookmarkPlus, Repeat } from "lucide-react";
import { LyricLine, Track, formatMs } from "../types";

interface Props {
  track: Track;
  isPlaying: boolean;
  positionMs: number;
  durationMs: number;
  lyrics: LyricLine[];
  activeLyricIdx: number;
  analyser: AnalyserNode | null;
  onClose: () => void;
  onTogglePlay: () => void;
  onPrev: () => void;
  onNext: () => void;
  onSeek: (ms: number) => void;
  onSliceLyric: (lyricText: string, ms: number) => void;
}

const BUCKETS = 220;
const BAND_LABELS = ["SUB", "BASS", "MID", "HIGH-M", "TREBLE"];
const BAND_RANGES: [number, number][] = [
  [0, 3],
  [3, 9],
  [9, 24],
  [24, 52],
  [52, 96],
];

export const SpectralMonitor: React.FC<Props> = ({
  track,
  isPlaying,
  positionMs,
  durationMs,
  lyrics,
  activeLyricIdx,
  analyser,
  onClose,
  onTogglePlay,
  onPrev,
  onNext,
  onSeek,
  onSliceLyric,
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  // Recorded real 5-band FFT terrain: 5 x BUCKETS, values in 0..1
  const terrainRef = useRef<Float32Array[]>(
    Array.from({ length: 5 }, () => new Float32Array(BUCKETS))
  );
  const progress = durationMs > 0 ? Math.max(0, Math.min(1, positionMs / durationMs)) : 0;
  const progressRef = useRef(progress);
  progressRef.current = progress;

  // Reset seismograph paper tape when switching tracks
  useEffect(() => {
    terrainRef.current = Array.from({ length: 5 }, () => new Float32Array(BUCKETS));
  }, [track.id]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    let rafId = 0;
    const freqData = analyser ? new Uint8Array(analyser.frequencyBinCount) : null;

    const draw = () => {
      const dpr = window.devicePixelRatio || 1;
      const rect = canvas.getBoundingClientRect();
      const tw = Math.max(1, Math.floor(rect.width * dpr));
      const th = Math.max(1, Math.floor(rect.height * dpr));
      if (canvas.width !== tw || canvas.height !== th) {
        canvas.width = tw;
        canvas.height = th;
      }
      const ctx = canvas.getContext("2d");
      if (!ctx) return;

      const p = progressRef.current;
      const bucketIdx = Math.min(BUCKETS - 1, Math.max(0, Math.floor(p * (BUCKETS - 1))));

      // Sample real FFT frequencies into the current seismograph bucket
      if (isPlaying && analyser && freqData) {
        analyser.getByteFrequencyData(freqData);
        for (let b = 0; b < 5; b++) {
          const [start, end] = BAND_RANGES[b];
          let sum = 0;
          let cnt = 0;
          for (let k = start; k < Math.min(end, freqData.length); k++) {
            sum += freqData[k];
            cnt++;
          }
          const avg = cnt > 0 ? sum / (cnt * 255) : 0;
          const boosted = Math.min(1, Math.pow(avg, 0.85) * 1.15);
          const arr = terrainRef.current[b];
          arr[bucketIdx] = Math.max(arr[bucketIdx] * 0.75, boosted);
        }
      }

      ctx.save();
      ctx.scale(dpr, dpr);
      const w = rect.width;
      const h = rect.height;
      ctx.clearRect(0, 0, w, h);

      const leftPad = 42;
      const rightPad = 10;
      const plotW = Math.max(1, w - leftPad - rightPad);
      const cursorX = leftPad + p * plotW;
      const topPad = 20;
      const bottomPad = 24;
      const rowStep = (h - topPad - bottomPad) / 5;

      for (let t = 0; t < 5; t++) {
        const baseY = topPad + (t + 0.85) * rowStep;
        const arr = terrainRef.current[t];

        // Band label on the left
        ctx.font = "10px 'Share Tech Mono', monospace";
        ctx.fillStyle = "rgba(28, 29, 31, 0.45)";
        ctx.fillText(BAND_LABELS[t], 4, baseY - 2);

        // Unplayed mechanical baseline to the right
        ctx.beginPath();
        ctx.moveTo(leftPad, baseY);
        ctx.lineTo(leftPad + plotW, baseY);
        ctx.strokeStyle = "rgba(28, 29, 31, 0.14)";
        ctx.lineWidth = 1;
        ctx.stroke();

        // Recorded seismograph ridgeline up to bucketIdx
        if (bucketIdx > 0) {
          ctx.beginPath();
          ctx.moveTo(leftPad, baseY);
          for (let i = 0; i <= bucketIdx; i++) {
            const x = leftPad + (i / (BUCKETS - 1)) * plotW;
            const prev = arr[Math.max(0, i - 1)];
            const curr = arr[i];
            const next = arr[Math.min(BUCKETS - 1, i + 1)];
            const smoothed = prev * 0.25 + curr * 0.5 + next * 0.25;
            const y = baseY - smoothed * (rowStep * 0.82);
            ctx.lineTo(x, y);
          }

          // Subtle paper-ink fill under the ridgeline
          ctx.save();
          ctx.lineTo(cursorX, baseY);
          ctx.closePath();
          ctx.fillStyle = "rgba(28, 29, 31, 0.08)";
          ctx.fill();
          ctx.restore();

          // Crisp mechanical ink stroke
          ctx.strokeStyle = "#1C1D1F";
          ctx.lineWidth = 1.65;
          ctx.stroke();

          // Live stylus contact point on the needle
          const liveVal = arr[bucketIdx];
          const liveY = baseY - liveVal * (rowStep * 0.82);
          ctx.beginPath();
          ctx.arc(cursorX, liveY, 2.3, 0, Math.PI * 2);
          ctx.fillStyle = "#1C1D1F";
          ctx.fill();
        }
      }

      // Vertical mechanical playhead needle
      ctx.beginPath();
      ctx.moveTo(cursorX, 8);
      ctx.lineTo(cursorX, h - 10);
      ctx.strokeStyle = "#1C1D1F";
      ctx.lineWidth = 1.4;
      ctx.stroke();

      // Lime indicator dot at needle bottom
      ctx.beginPath();
      ctx.arc(cursorX, h - 10, 4.8, 0, Math.PI * 2);
      ctx.fillStyle = "#D4F542";
      ctx.strokeStyle = "#1C1D1F";
      ctx.lineWidth = 1.4;
      ctx.fill();
      ctx.stroke();

      ctx.restore();

      if (isPlaying) {
        rafId = requestAnimationFrame(draw);
      }
    };

    draw();
    return () => cancelAnimationFrame(rafId);
  }, [track.id, isPlaying, progress, analyser]);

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
              <div className="w-16 h-16 neu-pressed rounded-2xl p-1.5 shrink-0 overflow-hidden">
                {track.cover_url && (
                  <img
                    src={track.cover_url}
                    referrerPolicy="no-referrer"
                    alt=""
                    className="w-full h-full object-cover rounded-xl"
                  />
                )}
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
            <canvas
              ref={canvasRef}
              onClick={(e) => {
                const rect = e.currentTarget.getBoundingClientRect();
                const leftPad = 42;
                const rightPad = 10;
                const plotW = Math.max(1, rect.width - leftPad - rightPad);
                const frac = Math.max(0, Math.min(1, (e.clientX - rect.left - leftPad) / plotW));
                onSeek(frac * durationMs);
              }}
              className="w-full flex-1 cursor-pointer min-h-[180px]"
            />
          </div>

          <div className="neu-pressed dot-matrix rounded-2xl px-5 py-3 flex items-center justify-between">
            <div className="flex items-center gap-3">
              <button onClick={onPrev} className="neu-raised-sm w-10 h-10 rounded-full flex items-center justify-center">
                <SkipBack className="w-4 h-4" />
              </button>
              <button
                onClick={onTogglePlay}
                className="w-12 h-12 rounded-full bg-charcoal text-limeSignal flex items-center justify-center shadow-md"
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
          <div className="flex-1 neu-pressed dot-matrix rounded-2xl p-5 overflow-y-auto space-y-3">
            {lyrics.length === 0 ? (
              <div className="h-full flex items-center justify-center text-sm text-neutral-400">
                暂无同步歌词
              </div>
            ) : (
              lyrics.map((line, i) => {
                const active = i === activeLyricIdx;
                return (
                  <div
                    key={`${line.time_ms}-${i}`}
                    onClick={() => onSeek(line.time_ms)}
                    className={`group flex items-center justify-between gap-2 px-3 py-1.5 rounded-xl cursor-pointer transition ${
                      active ? "bg-raised/90 shadow-sm" : "hover:bg-raised/40"
                    }`}
                  >
                    <p
                      className={`leading-relaxed ${
                        active ? "text-base font-bold text-charcoal" : "text-sm text-neutral-400"
                      }`}
                    >
                      {active && <span className="text-lime-600 mr-1.5">▸</span>}
                      {line.text}
                    </p>
                    <button
                      onClick={(e) => {
                        e.stopPropagation();
                        onSliceLyric(line.text, line.time_ms);
                      }}
                      className="opacity-0 group-hover:opacity-100 shrink-0 bg-charcoal text-white text-[11px] px-2.5 py-1 rounded-full transition"
                    >
                      切片记入日记
                    </button>
                  </div>
                );
              })
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
