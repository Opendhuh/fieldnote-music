import type { MouseEvent } from "react";
import type { OnlineSource, Track } from "./types";

export const sourceNames: Record<OnlineSource, string> = { BILI: "B 站", NCM: "网易云", QQ: "QQ 音乐" };
export type OpenTrackMenu = (event: MouseEvent<HTMLElement>, track: Track, queueIndex?: number) => void;

export function trackPageUrl(track: Track): string | null {
  const id = encodeURIComponent(track.source_id);
  if (!id) return null;
  switch (track.source) {
    case "BILI": return `https://www.bilibili.com/video/${id}`;
    case "NCM": return `https://music.163.com/song?id=${id}`;
    case "QQ": return `https://y.qq.com/n/ryqq/songDetail/${id}`;
    default: return null;
  }
}

export function checkAudioSource(url: string): Promise<void> {
  return new Promise((resolve, reject) => {
    const audio = new Audio();
    const timer = window.setTimeout(() => finish(new Error("候选音源读取超时。")), 12000);
    function finish(error?: Error) {
      window.clearTimeout(timer);
      audio.oncanplay = null;
      audio.onerror = null;
      audio.removeAttribute("src");
      audio.load();
      if (error) reject(error);
      else resolve();
    }
    audio.crossOrigin = "anonymous";
    audio.preload = "auto";
    audio.oncanplay = () => finish();
    audio.onerror = () => finish(new Error("候选音源无法播放。"));
    audio.src = url;
  });
}
