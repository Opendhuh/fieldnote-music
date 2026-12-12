import type { PlayMode } from "../types";

export const storageKeys = {
  favorites: "fn_favorites",
  diaries: "fn_diaries",
  playlists: "fn_playlists",
  appearance: "fn_appearance",
  volume: "fn_volume",
  playMode: "fn_play_mode",
} as const;

export function readList<T>(key: "favorites" | "diaries" | "playlists"): T[] {
  try {
    const saved = JSON.parse(localStorage.getItem(storageKeys[key]) ?? "[]");
    return Array.isArray(saved) ? saved : [];
  } catch {
    return [];
  }
}

export function readVolume() {
  const saved = Number(localStorage.getItem(storageKeys.volume) ?? "0.85");
  return Number.isFinite(saved) && saved >= 0 && saved <= 1 ? saved : 0.85;
}

export function readPlayMode(): PlayMode {
  const mode = localStorage.getItem(storageKeys.playMode);
  return mode === "SINGLE" || mode === "SHUFFLE" ? mode : "LIST";
}

export function downloadText(filename: string, text: string, type: string) {
  const url = URL.createObjectURL(new Blob([text], { type }));
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
