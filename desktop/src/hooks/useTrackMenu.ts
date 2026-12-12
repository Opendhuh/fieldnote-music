import { useCallback, useEffect, useRef, useState } from "react";
import { invoke } from "@tauri-apps/api/core";
import type { Track } from "../types";
import type { TrackMenuTarget } from "../components/TrackActions";
import { trackPageUrl, type OpenTrackMenu } from "../trackActions";

export function useTrackMenu() {
  const [trackMenu, setTrackMenu] = useState<TrackMenuTarget | null>(null);
  const [sourcePicker, setSourcePicker] = useState<TrackMenuTarget | null>(null);
  const [trackNotice, setTrackNotice] = useState("");
  const noticeTimeout = useRef(0);
  useEffect(() => () => window.clearTimeout(noticeTimeout.current), []);

  function showNotice(message: string) {
    window.clearTimeout(noticeTimeout.current);
    setTrackNotice(message);
    noticeTimeout.current = window.setTimeout(() => setTrackNotice(""), 2600);
  }

  const openTrackMenu = useCallback<OpenTrackMenu>((event, track, queueIndex) => {
    event.preventDefault();
    const anchor = event.currentTarget.closest("button") ?? event.currentTarget.querySelector("button") ?? event.currentTarget;
    const rect = anchor.getBoundingClientRect();
    setTrackMenu({ track, queueIndex, anchor, x: event.clientX || rect.left, y: event.clientY || rect.bottom });
  }, []);

  function closeTrackMenu(restoreFocus = true) {
    if (restoreFocus && trackMenu?.anchor.isConnected) trackMenu.anchor.focus();
    setTrackMenu(null);
  }

  async function copyTrack(track: Track, field: "title" | "source") {
    try {
      const value = field === "title" ? track.title : track.source === "LOCAL"
        ? await invoke<string>("local_track_path", { id: track.id }) : trackPageUrl(track);
      if (!value) throw new Error("找不到该曲目的链接。");
      await navigator.clipboard.writeText(value);
      showNotice(field === "title" ? "已复制歌名" : track.source === "LOCAL" ? "已复制文件路径" : "已复制音源链接");
    } catch {
      showNotice("复制失败，请重试。");
    }
  }

  function closeSourcePicker() {
    if (sourcePicker?.anchor.isConnected) sourcePicker.anchor.focus();
    setSourcePicker(null);
  }

  return {
    trackMenu, openTrackMenu, closeTrackMenu, sourcePicker, setSourcePicker, closeSourcePicker,
    showNotice, trackNotice, copyTrack,
  };
}
