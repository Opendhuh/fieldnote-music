import { useLayoutEffect, useRef } from "react";
import { useReducedMotion } from "./useReducedMotion";

export function OscilloscopeProgress({ progress, isPlaying, accent }: {
  progress: number;
  isPlaying: boolean;
  accent: string;
}) {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const progressRef = useRef(progress);
  const drawRef = useRef<(() => void) | null>(null);
  const elapsed = useRef(0);
  const reducedMotion = useReducedMotion();

  useLayoutEffect(() => {
    const canvas = canvasRef.current;
    const ctx = canvas?.getContext("2d");
    if (!canvas || !ctx) return;
    const running = isPlaying && !reducedMotion;
    let width = 0;
    let height = 0;
    let ratio = 1;
    let frame = 0;
    let previousTime: number | undefined;

    function draw() {
      if (!ctx || !width || !height) return;
      ctx.setTransform(ratio, 0, 0, ratio, 0, 0);
      ctx.clearRect(0, 0, width, height);

      const center = height / 2;
      const cursor = 5 + progressRef.current * Math.max(0, width - 10);
      const traceWidth = cursor - 5;
      const age = (elapsed.current + 1900) % 2250;
      const cycle = Math.floor((elapsed.current + 1900) / 2250);
      const peaks = 1 + cycle % 3;
      const sigma = 0.044 + peaks * 0.018;
      const head = age / 850 - 0.1;
      const hit = traceWidth > 2 && !reducedMotion ? Math.max(0, 1 - (age - 935) / 400) : 0;
      const ripple = head >= 1 ? hit : 0;

      ctx.beginPath();
      for (let index = 1; index < 8; index++) {
        const x = 5 + index * (width - 10) / 8;
        ctx.moveTo(x, 5);
        ctx.lineTo(x, height - 5);
      }
      ctx.moveTo(5, center);
      ctx.lineTo(width - 5, center);
      ctx.strokeStyle = "rgba(255,255,255,.2)";
      ctx.lineWidth = 1;
      ctx.stroke();

      if (traceWidth > 2) {
        ctx.beginPath();
        for (let index = 0; index <= 72; index++) {
          const part = index / 72;
          const normalized = (part - head) / sigma;
          const shape = reducedMotion || Math.abs(normalized) > 3 ? 0
            : Math.exp(-(normalized * normalized)) * Math.sin(normalized * peaks * Math.PI * 1.65)
              * Math.min(1, part * 18, (1 - part) * 18) * (cycle % 2 ? 1 : -1);
          const x = 5 + part * traceWidth;
          const y = center - shape * height * 0.37;
          if (index === 0) ctx.moveTo(x, y);
          else ctx.lineTo(x, y);
        }
        ctx.lineCap = "round";
        ctx.strokeStyle = accent;
        ctx.globalAlpha = 0.24;
        ctx.lineWidth = 5;
        ctx.stroke();
        ctx.globalAlpha = 1;
        ctx.lineWidth = 1.5;
        ctx.stroke();
      }

      if (ripple > 0) {
        ctx.beginPath();
        ctx.arc(cursor, center, 5 + (1 - ripple) * 12, 0, Math.PI * 2);
        ctx.globalAlpha = ripple * 0.75;
        ctx.strokeStyle = accent;
        ctx.stroke();
        ctx.globalAlpha = 1;
      }
      ctx.beginPath();
      ctx.arc(cursor, center, 3.1 + ripple * 1.3, 0, Math.PI * 2);
      ctx.fillStyle = accent;
      ctx.fill();
    }

    function resize() {
      if (!canvas) return;
      width = canvas.clientWidth;
      height = canvas.clientHeight;
      ratio = Math.min(window.devicePixelRatio || 1, 2);
      canvas.width = Math.max(1, Math.round(width * ratio));
      canvas.height = Math.max(1, Math.round(height * ratio));
      draw();
    }

    function animate(now: number) {
      if (previousTime !== undefined && progressRef.current > 0.01) {
        elapsed.current += Math.min(50, now - previousTime);
      }
      previousTime = now;
      draw();
      frame = requestAnimationFrame(animate);
    }

    drawRef.current = draw;
    const observer = new ResizeObserver(resize);
    observer.observe(canvas);
    resize();
    if (running) frame = requestAnimationFrame(animate);
    return () => {
      observer.disconnect();
      cancelAnimationFrame(frame);
      drawRef.current = null;
    };
  }, [accent, isPlaying, reducedMotion]);

  useLayoutEffect(() => {
    progressRef.current = progress;
    drawRef.current?.();
  }, [progress]);

  return <canvas ref={canvasRef} className="fn-oscilloscope" aria-hidden="true" />;
}
