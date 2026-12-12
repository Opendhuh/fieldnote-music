import { normalizeAppearance, type Appearance } from "./components/AppearanceSettings";
import { replaceListeningHistory, serializeHistory } from "./listeningHistory";
import { maxImageBytes, replaceImages, validateImage, type AppearanceImages } from "./useWallpaper";
import type { DiaryEntry, PlayHistoryItem, Playlist, PlayMode, Track } from "./types";
import { storageKeys } from "./services/storage";

export interface DesktopData {
  favorites: Track[];
  history: PlayHistoryItem[];
  diaries: DiaryEntry[];
  playlists: Playlist[];
  appearance: Appearance;
  playMode: PlayMode;
  volume: number;
  images: AppearanceImages;
}

export interface BackupPreview {
  data: Partial<DesktopData>;
  exportedAt?: string;
  legacy: boolean;
}

const schema = "fieldnote-backup-v2";
const legacySchema = "fieldnote-backup-v1";

function encodeImage(image: Blob | null): Promise<string | null> {
  if (!image) return Promise.resolve(null);
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result as string);
    reader.onerror = () => reject(new Error("读取图片失败，请重试。"));
    reader.readAsDataURL(image);
  });
}

async function decodeImage(value: unknown): Promise<Blob | null> {
  if (value === null) return null;
  if (typeof value !== "string") throw new Error("缺少图片数据。");
  const header = /^data:(image\/(?:png|jpeg|webp));base64,/.exec(value);
  if (!header || value.length > 4 * Math.ceil(maxImageBytes / 3) + header[0].length) {
    throw new Error("图片格式或大小不符合要求。");
  }
  let bytes: string;
  try {
    bytes = atob(value.slice(header[0].length));
  } catch {
    throw new Error("图片数据已损坏。");
  }
  const buffer = new Uint8Array(bytes.length);
  for (let i = 0; i < bytes.length; i++) buffer[i] = bytes.charCodeAt(i);
  const image = new Blob([buffer], { type: header[1] });
  await validateImage(image);
  return image;
}

export async function encodeBackup(data: DesktopData) {
  const { favorites, history, diaries, playlists, appearance, playMode, volume, images } = data;
  return JSON.stringify({
    schema, platform: "windows", exported_at: new Date().toISOString(),
    favorites, history, diaries, playlists, appearance, playMode, volume,
    images: { wallpaper: await encodeImage(images.wallpaper), ascii: await encodeImage(images.ascii) },
  });
}

function isTrack(track: Track) {
  return track && typeof track.id === "string" && typeof track.source_id === "string"
    && typeof track.title === "string" && typeof track.artist === "string"
    && typeof track.cover_url === "string" && typeof track.quality_tag === "string"
    && Number.isFinite(track.duration_ms) && ["LOCAL", "BILI", "QQ", "NCM"].includes(track.source);
}

function isDay(value: string) {
  if (typeof value !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
  const date = new Date(value);
  return Number.isFinite(date.getTime()) && date.toISOString().slice(0, 10) === value;
}

function isEntry(entry: PlayHistoryItem) {
  return isTrack(entry.track) && isDay(entry.date_key) && Number.isFinite(entry.played_at)
    && Number.isInteger(entry.hour) && entry.hour >= 0 && entry.hour < 24;
}

function isDiary(entry: DiaryEntry) {
  return isDay(entry.date_key) && Number.isFinite(entry.created_at)
    && typeof entry.mood === "string" && typeof entry.content === "string"
    && (entry.track === undefined || isTrack(entry.track))
    && (entry.slice_ms === undefined || Number.isFinite(entry.slice_ms))
    && (entry.slice_lyric === undefined || typeof entry.slice_lyric === "string");
}

function isPlaylist(list: Playlist) {
  return typeof list.name === "string" && Array.isArray(list.tracks) && list.tracks.every(isTrack);
}

function validRows<T extends { id: string }>(rows: T[], valid: (row: T) => boolean) {
  if (!Array.isArray(rows)) return false;
  const ids = new Set<string>();
  for (const row of rows) {
    if (!row || typeof row.id !== "string" || ids.has(row.id) || !valid(row)) return false;
    ids.add(row.id);
  }
  return true;
}

function checkedAppearance(input: Appearance) {
  const appearance = normalizeAppearance(input);
  const valid = (Object.keys(appearance) as (keyof Appearance)[]).every((key) =>
    key === "ascii" ? Object.entries(appearance.ascii).every(([name, value]) =>
      input?.ascii?.[name as keyof Appearance["ascii"]] === value) : input?.[key] === appearance[key]);
  if (!valid) throw new Error("外观或 ASCII 设置无效。");
  return appearance;
}

export async function readBackup(file: File): Promise<BackupPreview> {
  let raw;
  try {
    raw = JSON.parse(await file.text());
  } catch {
    throw new Error("无法读取 JSON，请检查备份文件。");
  }
  const legacy = raw?.schema === legacySchema;
  const supported = legacy ? !String(raw.platform ?? "").toLowerCase().startsWith("android")
    : raw?.schema === schema && raw.platform === "windows";
  if (!supported) {
    throw new Error("请选择 Fieldnote Music Windows 版备份。");
  }
  const data: Partial<DesktopData> = {};
  if (!legacy || "favorites" in raw) {
    if (!validRows(raw.favorites, isTrack)) throw new Error("收藏数据无效。");
    data.favorites = raw.favorites;
  }
  if (!legacy || "history" in raw) {
    if (!validRows(raw.history, isEntry)) throw new Error("听歌记录无效或存在重复记录。");
    data.history = raw.history.sort((a: PlayHistoryItem, b: PlayHistoryItem) => b.played_at - a.played_at);
  }
  if (!legacy || "diaries" in raw) {
    if (!validRows(raw.diaries, isDiary)) throw new Error("音乐日记数据无效。");
    data.diaries = raw.diaries;
  }
  if (!legacy || "playlists" in raw) {
    if (!validRows(raw.playlists, isPlaylist)) throw new Error("歌单数据无效。");
    data.playlists = raw.playlists;
  }
  if (!Object.keys(data).length) throw new Error("备份中没有可恢复的数据。");
  if (!legacy) {
    data.appearance = checkedAppearance(raw.appearance);
    if (!["SINGLE", "LIST", "SHUFFLE"].includes(raw.playMode)
      || !Number.isFinite(raw.volume) || raw.volume < 0 || raw.volume > 1) {
      throw new Error("播放模式或音量无效。");
    }
    data.volume = raw.volume;
    data.playMode = raw.playMode;
    data.images = {
      wallpaper: await decodeImage(raw.images?.wallpaper),
      ascii: await decodeImage(raw.images?.ascii),
    };
  }
  const date = typeof raw.exported_at === "string" ? Date.parse(raw.exported_at) : NaN;
  return { data, legacy, exportedAt: Number.isFinite(date) ? new Date(date).toLocaleString() : undefined };
}

// Queue new plays behind the restore. Commit history last so a failed write
// aborts its own transaction and only the smaller stores need to be rolled back.
export function restoreBackup(data: Partial<DesktopData>, previousImages: AppearanceImages) {
  return serializeHistory(async () => {
    const updates = [
      [storageKeys.favorites, JSON.stringify(data.favorites)],
      [storageKeys.diaries, JSON.stringify(data.diaries)],
      [storageKeys.playlists, JSON.stringify(data.playlists)],
      [storageKeys.appearance, JSON.stringify(data.appearance)],
      [storageKeys.playMode, data.playMode],
      [storageKeys.volume, data.volume?.toString()],
    ] as const;
    const undo: Array<() => void | Promise<unknown>> = [];
    try {
      for (const [key, value] of updates) {
        if (value === undefined) continue;
        const old = localStorage.getItem(key);
        if (old === value) continue;
        localStorage.setItem(key, value);
        undo.push(() => old === null ? localStorage.removeItem(key) : localStorage.setItem(key, old));
      }
      if (data.images) {
        await replaceImages(data.images);
        undo.push(() => replaceImages(previousImages));
      }
      if (data.history) await replaceListeningHistory(data.history);
    } catch {
      let failed = false;
      for (const revert of undo.reverse()) {
        try { await revert(); } catch { failed = true; }
      }
      throw new Error(failed ? "恢复中断，部分数据未能回滚，请保留原备份并检查存储空间。" : "恢复失败，已保留原数据。请检查存储空间后重试。");
    }
  });
}
