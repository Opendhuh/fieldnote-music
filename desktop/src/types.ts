export interface Track {
  id: string;
  source: "BILI" | "NCM" | "QQ";
  source_id: string;
  title: string;
  artist: string;
  cover_url: string;
  duration_ms: number;
  quality_tag: string;
}

export interface ResolvedStream {
  proxy_url: string;
  bitrate_tag: string;
  actual_source: string;
}

export interface LyricLine {
  time_ms: number;
  text: string;
}

export interface LogEntry {
  time: string;
  level: "INFO" | "WARN" | "ERROR" | string;
  tag: string;
  message: string;
}

export interface PlayHistoryItem {
  id: string;
  track: Track;
  played_at: number;
  date_key: string; // YYYY-MM-DD
  hour: number;
}

export interface DiaryEntry {
  id: string;
  created_at: number;
  date_key: string;
  mood: string;
  content: string;
  track?: Track;
  slice_ms?: number;
  slice_lyric?: string;
}

export function formatMs(ms: number): string {
  const total = Math.max(0, Math.floor(ms / 1000));
  const m = Math.floor(total / 60);
  const s = total % 60;
  return `${String(m).padStart(2, "0")}:${String(s).padStart(2, "0")}`;
}

export function todayKey(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}
