import { useCallback, useEffect, useLayoutEffect, useRef, type RefObject } from "react";
import { createRidgelineHistory, recordRidgelinePeaks, ridgelineBin, type RidgelineHistory } from "../ridgelineHistory";
import { pushFrontendLog } from "../services/diagnostics";

export function useAudioAnalysis(
  audioRef: RefObject<HTMLAudioElement>,
  audioHasSource: RefObject<boolean>,
  currentTrackId: string | null,
  isPlaying: boolean,
) {
  const audioCtxRef = useRef<AudioContext | null>(null);
  const analyserRef = useRef<AnalyserNode | null>(null);
  const ridgelineRef = useRef<RidgelineHistory | null>(null);
  const ridgeline = (ridgelineRef.current ??= createRidgelineHistory());
  const ridgelineTrackIdRef = useRef<string | null>(null);

  useLayoutEffect(() => {
    if (ridgelineTrackIdRef.current === currentTrackId) return;
    ridgelineTrackIdRef.current = currentTrackId;
    for (const band of ridgeline) band.fill(0);
  }, [currentTrackId, ridgeline]);

  useEffect(() => {
    const audio = audioRef.current;
    const analyser = analyserRef.current;
    if (!isPlaying || !audio || !analyser) return;

    const frequencies = new Uint8Array(analyser.frequencyBinCount);
    const record = () => {
      const { currentTime, duration } = audio;
      if (!audioHasSource.current || audio.paused || audio.ended || audio.seeking
        || !Number.isFinite(duration) || duration <= 0 || audio.readyState < HTMLMediaElement.HAVE_CURRENT_DATA) return;

      analyser.getByteFrequencyData(frequencies);
      recordRidgelinePeaks(ridgeline, frequencies, ridgelineBin(currentTime / duration));
    };

    record();
    const timer = window.setInterval(record, 1000 / 30);
    return () => window.clearInterval(timer);
  }, [audioRef, audioHasSource, isPlaying, ridgeline]);

  const ensureAudioAnalyser = useCallback(() => {
    const el = audioRef.current;
    if (!el) return;
    if (!audioCtxRef.current) {
      try {
        const ctx = new AudioContext();
        const src = ctx.createMediaElementSource(el);
        const analyser = ctx.createAnalyser();
        analyser.fftSize = 256;
        analyser.smoothingTimeConstant = 0.72;
        src.connect(analyser);
        analyser.connect(ctx.destination);
        audioCtxRef.current = ctx;
        analyserRef.current = analyser;
      } catch (e) {
        pushFrontendLog("WARN", "FFT", `初始化频谱分析器失败: ${String(e)}`);
      }
    }
    if (audioCtxRef.current?.state === "suspended") {
      audioCtxRef.current.resume().catch(() => {});
    }
  }, [audioRef]);

  useEffect(() => () => {
    void audioCtxRef.current?.close().catch(() => {});
    audioCtxRef.current = null;
    analyserRef.current = null;
  }, []);

  return { ridgelineRef, ensureAudioAnalyser };
}
