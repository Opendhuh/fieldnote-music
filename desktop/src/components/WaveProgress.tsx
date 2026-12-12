import { useLayoutEffect, useRef, type RefObject } from "react";
import { ridgelineBin, type RidgelineHistory } from "../ridgelineHistory";
import { useReducedMotion } from "./useReducedMotion";

interface Props {
  progress: number;
  isPlaying: boolean;
  history?: RefObject<RidgelineHistory>;
  accent: string;
}

export function WaveProgress({ progress, isPlaying, history, accent }: Props) {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const phase = useRef(0);
  const position = useRef(progress);
  const redraw = useRef<() => void>();
  const reduced = useReducedMotion();

  useLayoutEffect(() => {
    position.current = progress;
    redraw.current?.();
  }, [progress]);

  useLayoutEffect(() => {
    const canvas = canvasRef.current;
    const ctx = canvas?.getContext("2d");
    if (!canvas || !ctx) return;
    let width = 0;
    let ink = "";
    let frame = 0;
    let last = performance.now();
    const draw = () => {
      const span = width - 16;
      if (span < 1) return;
      const count = Math.max(2, Math.floor(span / 3.6));
      const head = position.current * span;
      const bands = history?.current;
      const t = reduced ? 0 : phase.current;
      ctx.clearRect(0, 0, width, 44);
      ctx.lineCap = "round";
      ctx.lineWidth = 2;
      ctx.strokeStyle = ink;
      for (let i = 0; i <= count; i++) {
        const x = i * span / count;
        const bin = ridgelineBin(i / count);
        // Recorded FFT bins shape the played section. Unheard parts use faint decorative ticks.
        const energy = bands && x <= head
          ? bands[0][bin] * 0.22 + bands[1][bin] * 0.28 + bands[2][bin] * 0.26
            + bands[3][bin] * 0.16 + bands[4][bin] * 0.08
          : 0;
        const envelope = Math.abs(Math.sin(i * 0.16) * Math.cos(i * 0.071));
        const base = 1 + (0.4 + 0.6 * Math.abs(Math.sin(i * 7.25))) * (2 + envelope * 6);
        const near = Math.max(0, 1 - Math.abs(x - head) / 48);
        const ripple = near * (2.5 + 2.4 * Math.sin(t * 6 - x * 0.28));
        const h = Math.min(17, base + energy * 9 + ripple);
        ctx.globalAlpha = x <= head ? 1 : 0.23;
        ctx.beginPath();
        ctx.moveTo(x + 8, 22 - h);
        ctx.lineTo(x + 8, 22 + h);
        ctx.stroke();
      }
      ctx.globalAlpha = 1;
      ctx.fillStyle = accent;
      ctx.shadowColor = accent;
      ctx.shadowBlur = 6 + Math.sin(t * 4) * 3;
      ctx.beginPath();
      ctx.arc(head + 8, 22, 6, 0, Math.PI * 2);
      ctx.fill();
      ctx.shadowBlur = 0;
    };
    const resize = () => {
      const scale = Math.min(2, window.devicePixelRatio || 1);
      width = canvas.clientWidth;
      canvas.width = Math.round(width * scale);
      canvas.height = Math.round(44 * scale);
      ctx.setTransform(scale, 0, 0, scale, 0, 0);
      ink = getComputedStyle(canvas).color;
      draw();
    };
    const tick = (now: number) => {
      if (now - last >= 32) {
        phase.current += Math.min(0.1, (now - last) / 1000);
        last = now;
        draw();
      }
      frame = requestAnimationFrame(tick);
    };
    redraw.current = draw;
    const observer = new ResizeObserver(resize);
    observer.observe(canvas);
    resize();
    if (isPlaying && !reduced) frame = requestAnimationFrame(tick);
    return () => {
      redraw.current = undefined;
      observer.disconnect();
      cancelAnimationFrame(frame);
    };
  }, [history, isPlaying, reduced, accent]);

  return <canvas ref={canvasRef} className="w-full h-11" aria-hidden="true" />;
}
