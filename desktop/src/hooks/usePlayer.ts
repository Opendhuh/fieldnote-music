import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState, type AudioHTMLAttributes } from "react";
import { invoke } from "@tauri-apps/api/core";
import type { LyricLine, ResolvedStream, Track } from "../types";
import { checkAudioSource } from "../trackActions";
import { pushFrontendLog } from "../services/diagnostics";
import { readVolume, storageKeys } from "../services/storage";
import { useAudioAnalysis } from "./useAudioAnalysis";
import { useMediaControls } from "./useMediaControls";
import { useQueue } from "./useQueue";

interface PreparedTrack { stream: ResolvedStream; play: boolean; record: boolean }

export function usePlayer(autoFallback: boolean, recordPlay: (track: Track) => void) {
  const {
    queue, currentIndex, priorityCount, selectQueue, queueNext, removeQueued, nextTrack, previousIndex,
    playMode, setPlayMode, cyclePlayMode,
  } = useQueue();
  const [currentTrack, setCurrentTrack] = useState<Track | null>(null);
  const [isPlaying, setIsPlaying] = useState(false);
  const [positionMs, setPositionMs] = useState(0);
  const [durationMs, setDurationMs] = useState(0);
  const [volume, setVolume] = useState(readVolume);
  const [lyrics, setLyrics] = useState<LyricLine[]>([]);
  const [playbackError, setPlaybackError] = useState("");
  const [loadingTrack, setLoadingTrack] = useState(false);
  const playRequest = useRef(0);
  const pendingSeek = useRef(0);
  const audioHasSource = useRef(false);
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const { ensureAudioAnalyser, ridgelineRef } = useAudioAnalysis(audioRef, audioHasSource, currentTrack?.id ?? null, isPlaying);

  const currentPlayback = useRef({ queue, currentIndex, currentTrack, priorityCount });
  useLayoutEffect(() => {
    currentPlayback.current = { queue, currentIndex, currentTrack, priorityCount };
  }, [queue, currentIndex, currentTrack, priorityCount]);

  useEffect(() => {
    if (audioRef.current) audioRef.current.volume = volume;
    localStorage.setItem(storageKeys.volume, String(volume));
  }, [volume]);

  const activeLyricIdx = useMemo(() => {
    if (!lyrics.length) return -1;
    let idx = -1;
    for (let i = 0; i < lyrics.length; i++) {
      if (lyrics[i].time_ms <= positionMs + 300) idx = i;
      else break;
    }
    return idx;
  }, [lyrics, positionMs]);

  const playFromList = useCallback(async (list: Track[], idx: number, startMs = 0, priorityRemaining = 0, prepared?: PreparedTrack) => {
    const t = list[idx];
    if (!t) return;
    const request = ++playRequest.current;
    const audio = audioRef.current;
    audioHasSource.current = false;
    setPlaybackError("");
    setLoadingTrack(true);
    if (audio) {
      audio.pause();
      audio.removeAttribute("src");
      audio.load();
      ensureAudioAnalyser();
    }
    setIsPlaying(false);
    selectQueue({ queue: list, currentIndex: idx, priorityCount: priorityRemaining });
    setCurrentTrack(t);
    setLyrics([]);
    setPositionMs(startMs);
    setDurationMs(t.duration_ms);

    invoke<LyricLine[]>("fetch_lyrics", { track: t })
      .then((lrc) => { if (request === playRequest.current) setLyrics(lrc); })
      .catch(() => {});

    try {
      const resolved = prepared?.stream ?? await invoke<ResolvedStream>("resolve_track_stream", {
        track: t, autoFallback,
      });
      if (request !== playRequest.current || !audio) return;
      const updatedTrack = { ...t, quality_tag: resolved.bitrate_tag };
      setCurrentTrack(updatedTrack);
      pendingSeek.current = startMs / 1000;
      audioHasSource.current = true;
      audio.src = resolved.proxy_url;
      if (prepared?.play !== false) await audio.play();
      if (request !== playRequest.current) return;
      if (!prepared || prepared.record) recordPlay(updatedTrack);
    } catch (err) {
      if (request !== playRequest.current) return;
      audioHasSource.current = false;
      setIsPlaying(false);
      setPlaybackError(String(err));
      pushFrontendLog("ERROR", "AUDIO", `播放失败 (${t.title}): ${String(err)}`);
      if (prepared) throw err;
    } finally {
      if (request === playRequest.current) setLoadingTrack(false);
    }
  }, [autoFallback, ensureAudioAnalyser, recordPlay, selectQueue]);

  const togglePlay = () => {
    const a = audioRef.current;
    if (!a || loadingTrack) return;
    if (!audioHasSource.current) {
      if (queue.length) void playFromList(queue, Math.max(0, currentIndex), 0,
        currentIndex < 0 ? Math.max(0, priorityCount - 1) : priorityCount);
      return;
    }
    if (a.paused) {
      ensureAudioAnalyser();
      const request = playRequest.current;
      a.play().catch((error) => {
        if (request === playRequest.current) setPlaybackError(String(error));
      });
    } else {
      a.pause();
    }
  };

  function playNext() {
    const next = nextTrack();
    if (next) void playFromList(queue, next.index, 0, next.remaining);
  }

  function playPrev() {
    if (queue.length) void playFromList(queue, previousIndex);
  }

  const trackEnded = () => {
    const audio = audioRef.current;
    if (playMode === "SINGLE" && audio && audioHasSource.current) {
      audio.currentTime = 0;
      audio.play().catch((error) => setPlaybackError(String(error)));
    } else {
      playNext();
    }
  };

  const seekTo = (ms: number) => {
    const a = audioRef.current;
    if (!a || !audioHasSource.current || !Number.isFinite(a.duration)) return;
    a.currentTime = Math.max(0, Math.min(a.duration, ms / 1000));
    setPositionMs(a.currentTime * 1000);
  };

  async function switchTrackSource(target: { track: Track; queueIndex?: number }, candidate: Track) {
    const request = playRequest.current;
    const stream = await invoke<ResolvedStream>("resolve_track_stream", { track: candidate, autoFallback: false });
    await checkAudioSource(stream.proxy_url);
    if (request !== playRequest.current) throw new Error("播放已切到别的曲目，请重新选择音源。");

    const audio = audioRef.current;
    const { queue: activeQueue, currentIndex: activeIndex, currentTrack: activeTrack, priorityCount: activePriority } = currentPlayback.current;
    const oldUrl = audioHasSource.current ? audio?.currentSrc || audio?.src : undefined;
    const oldPosition = (audio?.currentTime ?? 0) * 1000;
    const wasPlaying = Boolean(audio && !audio.paused);
    const sameTrack = activeTrack?.id === target.track.id && (target.queueIndex === undefined || target.queueIndex === activeIndex);
    const originalIndex = sameTrack ? activeIndex
      : target.queueIndex !== undefined && activeQueue[target.queueIndex]?.id === target.track.id ? target.queueIndex
        : activeQueue.findIndex((item) => item.id === target.track.id);
    const next = [...activeQueue];
    const index = originalIndex < 0 ? next.length : originalIndex;
    next[index] = candidate;

    try {
      await playFromList(next, index, sameTrack ? oldPosition : 0, sameTrack ? activePriority : 0, {
        stream, play: !sameTrack || !oldUrl || wasPlaying, record: !sameTrack || !oldUrl,
      });
    } catch (error) {
      if (playRequest.current === request + 1 && oldUrl && activeTrack && activeQueue[activeIndex]) {
        await playFromList(activeQueue, activeIndex, oldPosition, activePriority, {
          stream: { proxy_url: oldUrl, bitrate_tag: activeTrack.quality_tag, actual_source: activeTrack.source },
          play: wasPlaying, record: false,
        }).catch(() => {});
      }
      throw error;
    }
  }

  useMediaControls(audioRef, currentTrack, isPlaying, { previous: playPrev, toggle: togglePlay, next: playNext, seek: seekTo });

  const audioProps: AudioHTMLAttributes<HTMLAudioElement> = {
    crossOrigin: "anonymous",
    onPlay(event) {
      if (audioHasSource.current) setIsPlaying(!event.currentTarget.paused);
    },
    onPause(event) {
      if (event.currentTarget.paused) setIsPlaying(false);
    },
    onLoadedMetadata(event) {
      const audio = event.currentTarget;
      if (!audioHasSource.current || !Number.isFinite(audio.duration)) return;
      setDurationMs(audio.duration * 1000);
      if (pendingSeek.current > 0) {
        audio.currentTime = Math.min(audio.duration, pendingSeek.current);
        pendingSeek.current = 0;
      }
    },
    onTimeUpdate(event) {
      if (!audioHasSource.current) return;
      const audio = event.currentTarget;
      setPositionMs(audio.currentTime * 1000);
      if (Number.isFinite(audio.duration)) setDurationMs(audio.duration * 1000);
    },
    onEnded: trackEnded,
    onError() {
      if (!audioHasSource.current) return;
      audioHasSource.current = false;
      setIsPlaying(false);
      setPlaybackError("音频无法播放。请重试，或检查文件格式和网络连接。");
      pushFrontendLog("ERROR", "AUDIO", "音频解码失败或音频流中断");
    },
  };

  return {
    audioRef, audioProps, currentTrack, isPlaying, positionMs, durationMs, volume, setVolume,
    playbackProgress: durationMs > 0 ? positionMs / durationMs : 0,
    queue, currentIndex, queueNext, removeQueued, playMode, setPlayMode, cyclePlayMode,
    lyrics, activeLyricIdx, ridgelineRef, playbackError, setPlaybackError,
    playFromList, playNext, playPrev, seekTo, togglePlay, switchTrackSource,
  };
}

export type Player = ReturnType<typeof usePlayer>;
