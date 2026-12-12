import { useEffect, useLayoutEffect, useRef, type RefObject } from "react";
import { listen } from "@tauri-apps/api/event";
import type { Track } from "../types";

interface MediaActions {
  previous: () => void;
  toggle: () => void;
  next: () => void;
  seek: (ms: number) => void;
}

export function useMediaControls(
  audioRef: RefObject<HTMLAudioElement>,
  currentTrack: Track | null,
  isPlaying: boolean,
  actions: MediaActions,
) {
  const controls = useRef(actions);
  useLayoutEffect(() => { controls.current = actions; }, [actions]);

  useEffect(() => {
    if (!("__TAURI_INTERNALS__" in window)) return;
    const unlisten = listen<"previous" | "toggle" | "next">("fieldnote-media-action", ({ payload }) => {
      controls.current[payload]?.();
    });
    return () => { unlisten.then((stop) => stop()).catch(() => {}); };
  }, []);

  useEffect(() => {
    if (!("mediaSession" in navigator)) return;
    navigator.mediaSession.metadata = currentTrack ? new MediaMetadata({
      title: currentTrack.title,
      artist: currentTrack.artist,
      artwork: currentTrack.cover_url ? [{ src: currentTrack.cover_url }] : [],
    }) : null;
    navigator.mediaSession.playbackState = currentTrack ? (isPlaying ? "playing" : "paused") : "none";
  }, [currentTrack, isPlaying]);

  useEffect(() => {
    if (!("mediaSession" in navigator)) return;
    const handlers: Partial<Record<MediaSessionAction, MediaSessionActionHandler>> = {
      play: () => { if (audioRef.current?.paused) controls.current.toggle(); },
      pause: () => audioRef.current?.pause(),
      previoustrack: () => controls.current.previous(),
      nexttrack: () => controls.current.next(),
      seekforward: ({ seekOffset }) => {
        if (audioRef.current) controls.current.seek((audioRef.current.currentTime + (seekOffset ?? 15)) * 1000);
      },
      seekbackward: ({ seekOffset }) => {
        if (audioRef.current) controls.current.seek((audioRef.current.currentTime - (seekOffset ?? 15)) * 1000);
      },
      seekto: ({ seekTime }) => { if (seekTime !== undefined) controls.current.seek(seekTime * 1000); },
    };
    const supported = Object.keys(handlers) as MediaSessionAction[];
    for (const action of supported) {
      try { navigator.mediaSession.setActionHandler(action, handlers[action] ?? null); } catch { /* WebView capability */ }
    }
    return () => {
      for (const action of supported) {
        try { navigator.mediaSession.setActionHandler(action, null); } catch { /* WebView capability */ }
      }
    };
  }, [audioRef]);
}
