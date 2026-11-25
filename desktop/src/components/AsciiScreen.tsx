import { useEffect, useRef } from "react";
import { useReducedMotion } from "./useReducedMotion";

const glyphs = " .,:;=+*#%@";
const screenBlack = "#08100e";

function paintGlyphs(layer: CanvasRenderingContext2D, image: HTMLImageElement | null, columns: number, rows: number) {
  const { width, height } = layer.canvas;
  const sampleCanvas = document.createElement("canvas");
  sampleCanvas.width = columns;
  sampleCanvas.height = rows;
  const sample = sampleCanvas.getContext("2d", { willReadFrequently: true });
  if (!sample) return;

  if (image) {
    const ratio = width / height;
    const cropWidth = Math.min(image.naturalWidth, image.naturalHeight * ratio);
    const cropHeight = Math.min(image.naturalHeight, image.naturalWidth / ratio);
    sample.fillStyle = screenBlack;
    sample.fillRect(0, 0, columns, rows);
    sample.drawImage(image, (image.naturalWidth - cropWidth) / 2, (image.naturalHeight - cropHeight) / 2,
      cropWidth, cropHeight, 0, 0, columns, rows);
  } else {
    const gradient = sample.createLinearGradient(0, rows, columns, 0);
    gradient.addColorStop(0, "#173f35");
    gradient.addColorStop(0.33, "#70b235");
    gradient.addColorStop(0.59, "#d0ee62");
    gradient.addColorStop(0.82, "#345944");
    gradient.addColorStop(1, "#16332e");
    sample.fillStyle = gradient;
    sample.fillRect(0, 0, columns, rows);
  }

  const pixels = sample.getImageData(0, 0, columns, rows).data;
  const cellWidth = width / columns;
  const cellHeight = height / rows;
  layer.fillStyle = screenBlack;
  layer.fillRect(0, 0, width, height);
  layer.font = `${Math.min(cellWidth * 1.54, cellHeight * 0.95)}px monospace`;
  layer.textAlign = "center";
  layer.textBaseline = "middle";

  for (let row = 0; row < rows; row++) {
    for (let column = 0; column < columns; column++) {
      const offset = (row * columns + column) * 4;
      const red = pixels[offset];
      const green = pixels[offset + 1];
      const blue = pixels[offset + 2];
      const luminance = (red * 0.2126 + green * 0.7152 + blue * 0.0722) / 255;
      const ripple = image ? 0 : Math.sin(column * 0.24 + row * 0.73) * 0.13;
      const glyph = Math.max(0, Math.min(glyphs.length - 1, Math.round((luminance + ripple) * (glyphs.length - 1))));
      if (glyph === 0) continue;
      layer.fillStyle = `rgb(${red} ${green} ${blue} / ${0.55 + luminance * 0.45})`;
      layer.fillText(glyphs[glyph], (column + 0.5) * cellWidth, (row + 0.5) * cellHeight);
    }
  }
}

export function AsciiScreen({ imageUrl, isPlaying }: { imageUrl: string | null; isPlaying: boolean }) {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const reducedMotion = useReducedMotion();
  const animate = useRef(false);
  const phase = useRef(0);
  const syncAnimation = useRef<(() => void) | null>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    const front = canvas?.getContext("2d", { alpha: false });
    const backing = document.createElement("canvas").getContext("2d", { alpha: false });
    if (!canvas || !front || !backing) return;
    const layer = backing.canvas;
    let image: HTMLImageElement | null = null;
    let ready = false;
    let rows = 0;
    let pad = 0;
    let frame = 0;
    let lastDraw = 0;

    const draw = () => {
      for (let row = 0; row < rows; row++) {
        const top = Math.round(row * canvas.height / rows);
        const end = Math.round((row + 1) * canvas.height / rows);
        const shift = Math.round(Math.sin(row * 0.34 + phase.current) * pad * 0.62);
        front.drawImage(layer, pad - shift, top, canvas.width, end - top, 0, top, canvas.width, end - top);
      }
    };

    const tick = (time: number) => {
      if (!animate.current || document.hidden) {
        frame = 0;
        return;
      }
      if (lastDraw === 0) lastDraw = time;
      const elapsed = time - lastDraw;
      if (elapsed >= 32) {
        phase.current = (phase.current + Math.min(elapsed, 64) * 0.00165) % (2 * Math.PI);
        draw();
        lastDraw = time;
      }
      frame = requestAnimationFrame(tick);
    };

    const sync = () => {
      if (animate.current && !document.hidden && ready) {
        if (!frame) {
          lastDraw = 0;
          frame = requestAnimationFrame(tick);
        }
      } else if (frame) {
        cancelAnimationFrame(frame);
        frame = 0;
      }
    };
    syncAnimation.current = sync;

    const repaint = () => {
      if (!document.hidden) {
        const { width, height } = canvas.getBoundingClientRect();
        ready = width >= 1 && height >= 1;
        if (ready) {
          const scale = Math.min(window.devicePixelRatio || 1, 2);
          canvas.width = Math.round(width * scale);
          canvas.height = Math.round(height * scale);
          pad = Math.round(scale * 12);
          layer.width = canvas.width + pad * 2;
          layer.height = canvas.height;
          rows = Math.max(1, Math.min(48, Math.round(height / 15)));
          const columns = Math.max(1, Math.min(120, Math.round((width + 24) / 9)));
          paintGlyphs(backing, image, columns, rows);
          draw();
        }
      }
      sync();
    };

    const observer = new ResizeObserver(repaint);
    observer.observe(canvas);
    document.addEventListener("visibilitychange", repaint);
    const source = imageUrl ? new Image() : null;
    if (source && imageUrl) {
      source.onload = () => { image = source; repaint(); };
      source.src = imageUrl;
    }
    repaint();

    return () => {
      if (source) source.onload = null;
      observer.disconnect();
      document.removeEventListener("visibilitychange", repaint);
      cancelAnimationFrame(frame);
      syncAnimation.current = null;
    };
  }, [imageUrl]);

  useEffect(() => {
    animate.current = isPlaying && !reducedMotion;
    syncAnimation.current?.();
  }, [isPlaying, reducedMotion]);

  return <canvas ref={canvasRef} className="fn-ascii-screen" aria-hidden="true" />;
}
