import React, { useEffect, useRef } from "react";
import { useReducedMotion } from "./useReducedMotion";

interface Props {
  seedKey: string;
  progress: number; // 0..1
  isPlaying: boolean;
  onSeek: (fraction: number) => void;
  accent?: string;
}

interface Particle {
  t: number; // 0 (start line) -> 1 (yellow dot)
  speed: number;
  arcOffset: number;
  size: number;
  color: string;
  wobbleFreq: number;
  wobblePhase: number;
}

const AURORA_COLORS = ["#D4F542", "#7FF58A", "#38E8D5", "#9D7BFF"];

export const RidgelineProgress: React.FC<Props> = ({ seedKey, progress, isPlaying, onSeek, accent = "#D4F542" }) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const particlesRef = useRef<Particle[]>([]);
  const phaseRef = useRef(0);
  const progressRef = useRef(progress);
  const reducedMotion = useReducedMotion();
  progressRef.current = progress;

  useEffect(() => {
    particlesRef.current = [];
  }, [seedKey]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const moving = isPlaying && !reducedMotion;
    let rafId = 0;

    const spawnParticle = (): Particle => ({
      t: Math.random() * 0.08,
      speed: 0.008 + Math.random() * 0.014,
      arcOffset: (Math.random() - 0.5) * 28,
      size: 1.4 + Math.random() * 2.0,
      color: AURORA_COLORS[Math.floor(Math.random() * AURORA_COLORS.length)],
      wobbleFreq: 2 + Math.random() * 4,
      wobblePhase: Math.random() * Math.PI * 2,
    });

    const draw = () => {
      const dpr = window.devicePixelRatio || 1;
      const rect = canvas.getBoundingClientRect();
      const targetW = Math.max(1, Math.floor(rect.width * dpr));
      const targetH = Math.max(1, Math.floor(rect.height * dpr));
      if (canvas.width !== targetW || canvas.height !== targetH) {
        canvas.width = targetW;
        canvas.height = targetH;
      }

      const ctx = canvas.getContext("2d");
      if (!ctx) return;

      ctx.save();
      ctx.scale(dpr, dpr);
      const w = rect.width;
      const h = rect.height;
      ctx.clearRect(0, 0, w, h);

      const padX = 8;
      const trackW = Math.max(1, w - padX * 2);
      const cy = h * 0.5;
      const p = Math.max(0, Math.min(1, progressRef.current));
      const startX = padX;
      const cursorX = startX + p * trackW;
      const phase = reducedMotion ? 0 : phaseRef.current;

      // 1. Subtle recessed glass track
      const trackH = 5;
      ctx.beginPath();
      ctx.roundRect(startX, cy - trackH / 2, trackW, trackH, 99);
      ctx.fillStyle = "rgba(255, 255, 255, 0.12)";
      ctx.fill();

      // 2. Liquid aurora progress bar
      if (cursorX > startX + 2) {
        const fillW = cursorX - startX;
        const grad = ctx.createLinearGradient(startX, 0, cursorX, 0);
        grad.addColorStop(0, "rgba(157, 123, 255, 0.85)");
        grad.addColorStop(0.45, "rgba(56, 232, 213, 0.92)");
        grad.addColorStop(1, accent);

        ctx.save();
        ctx.beginPath();
        ctx.roundRect(startX, cy - trackH / 2, fillW, trackH, 99);
        ctx.fillStyle = grad;
        ctx.shadowColor = "rgba(56, 232, 213, 0.45)";
        ctx.shadowBlur = 10;
        ctx.fill();

        // Liquid inner highlight shimmer flowing toward the dot
        ctx.clip();
        const shimmerX = startX + ((phase * 95) % (fillW + 80)) - 40;
        const shimmerGrad = ctx.createLinearGradient(shimmerX - 35, 0, shimmerX + 35, 0);
        shimmerGrad.addColorStop(0, "rgba(255,255,255,0)");
        shimmerGrad.addColorStop(0.5, "rgba(255,255,255,0.55)");
        shimmerGrad.addColorStop(1, "rgba(255,255,255,0)");
        ctx.fillStyle = shimmerGrad;
        ctx.fillRect(shimmerX - 35, cy - trackH / 2, 70, trackH);
        ctx.restore();
      }

      // 3. Aurora particles flying from start line and converging onto the yellow dot
      // Closer to the end -> denser particle stream!
      const desiredCount = Math.floor(6 + Math.pow(p, 1.35) * 52);
      const list = reducedMotion ? [] : particlesRef.current;

      if (moving && p > 0.01) {
        if (list.length < desiredCount && Math.random() < 0.35 + p * 0.55) {
          list.push(spawnParticle());
        }
        while (list.length > desiredCount + 8) {
          list.shift();
        }
      }

      for (let i = list.length - 1; i >= 0; i--) {
        const pt = list[i];
        if (moving) {
          // Gently accelerate as it gets pulled into the yellow dot
          pt.t += pt.speed * (0.7 + pt.t * 1.15);
        }
        if (pt.t >= 1 || cursorX <= startX + 4) {
          list.splice(i, 1);
          continue;
        }

        // Smooth curved path from startX to cursorX, converging tightly at t -> 1
        const px = startX + pt.t * (cursorX - startX);
        const envelope = Math.sin(pt.t * Math.PI);
        const wobble = Math.sin(pt.t * pt.wobbleFreq * Math.PI + pt.wobblePhase) * 2.5 * envelope;
        const py = cy + pt.arcOffset * envelope * (1 - pt.t * 0.35) + wobble;

        const alpha = Math.min(1, pt.t * 4) * (1 - Math.pow(pt.t, 3) * 0.35);
        ctx.save();
        ctx.globalAlpha = Math.max(0, alpha);
        ctx.beginPath();
        ctx.arc(px, py, pt.size * (0.65 + 0.5 * (1 - pt.t)), 0, Math.PI * 2);
        ctx.fillStyle = pt.color;
        ctx.shadowColor = pt.color;
        ctx.shadowBlur = 7;
        ctx.fill();
        ctx.restore();
      }

      // 4. Start line tiny anchor spark when playing
      if (phase > 0 && p > 0.01) {
        ctx.beginPath();
        ctx.arc(startX, cy, 2.2, 0, Math.PI * 2);
        ctx.fillStyle = "rgba(157, 123, 255, 0.85)";
        ctx.fill();
      }

      // 5. Glowing yellow/lime cursor dot (the only orb)
      const pulse = 1 + Math.sin(phase * 3.5) * 0.08;
      ctx.save();
      ctx.beginPath();
      ctx.arc(cursorX, cy, 5.2 * pulse, 0, Math.PI * 2);
      ctx.fillStyle = accent;
      ctx.shadowColor = accent;
      ctx.shadowBlur = 12 + p * 8;
      ctx.fill();
      ctx.restore();

      ctx.restore();

      if (moving) {
        phaseRef.current += 0.03;
        rafId = requestAnimationFrame(draw);
      }
    };

    draw();
    return () => cancelAnimationFrame(rafId);
  }, [seedKey, isPlaying, progress, accent, reducedMotion]);

  const handleClick = (e: React.MouseEvent<HTMLCanvasElement>) => {
    e.stopPropagation();
    const rect = e.currentTarget.getBoundingClientRect();
    const padX = 8;
    const trackW = Math.max(1, rect.width - padX * 2);
    const frac = Math.max(0, Math.min(1, (e.clientX - rect.left - padX) / trackW));
    onSeek(frac);
  };

  return (
    <canvas
      ref={canvasRef}
      onClick={handleClick}
      role="slider"
      tabIndex={0}
      aria-label="播放进度"
      aria-valuemin={0}
      aria-valuemax={100}
      aria-valuenow={Math.round(progress * 100)}
      onKeyDown={(event) => {
        if (!["ArrowLeft", "ArrowRight", "Home", "End"].includes(event.key)) return;
        event.preventDefault();
        event.stopPropagation();
        const next = event.key === "Home" ? 0 : event.key === "End" ? 1
          : progress + (event.key === "ArrowRight" ? 0.02 : -0.02);
        onSeek(Math.max(0, Math.min(1, next)));
      }}
      className="w-full h-11 cursor-pointer"
      title="点击液态进度条跳转进度"
    />
  );
};
