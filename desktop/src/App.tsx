import React, { useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import { invoke } from "@tauri-apps/api/core";
import { listen } from "@tauri-apps/api/event";
import { getCurrentWebview } from "@tauri-apps/api/webview";
import { version as desktopVersion } from "../src-tauri/tauri.conf.json";
import {
  Play,
  Pause,
  SkipBack,
  SkipForward,
  Heart,
  Volume2,
  Repeat,
  Terminal,
  Copy,
  Trash2,
  Music,
  Calendar,
  BookOpen,
  Settings,
  ExternalLink,
  CheckCircle2,
  Maximize2,
  Minimize2,
  Download,
  Upload,
  Repeat1,
  Shuffle,
  RefreshCw,
  ListMusic,
  FolderOpen,
  Plus,
  PictureInPicture2,
} from "lucide-react";
import {
  DiaryEntry,
  ImportedPlaylist,
  LogEntry,
  LyricLine,
  PlayHistoryItem,
  Playlist,
  OnlineSource,
  ResolvedStream,
  Track,
  formatMs,
  todayKey,
} from "./types";
import { SpectralMonitor, SpectralRidgeline } from "./components/SpectralMonitor";
import { DeskMode } from "./components/DeskMode";
import { createRidgelineHistory, recordRidgelinePeaks, ridgelineBin, type RidgelineHistory } from "./ridgelineHistory";
import { CalendarView } from "./components/CalendarView";
import { DiaryView } from "./components/DiaryView";
import { LibraryView, PlaylistDialog, BiliFolder, SourceFilter } from "./components/LibraryView";
import { AppearanceSettings, PlayerProgress, appearanceStyle, readAppearance } from "./components/AppearanceSettings";
import { CompactPlayer, QueueView } from "./components/QueueView";
import { LyricsPanel } from "./components/LyricsPanel";
import { useAppearanceImage } from "./useWallpaper";
import { WindowChrome } from "./components/WindowChrome";
import { SourcePicker, TrackMenu, type TrackMenuTarget } from "./components/TrackActions";
import { checkAudioSource, trackPageUrl, type OpenTrackMenu } from "./trackActions";
import { appendListeningHistory, legacyHistory, loadListeningHistory, replaceListeningHistory } from "./listeningHistory";

type Tab = "LIBRARY" | "CALENDAR" | "DIARY" | "ACCOUNTS" | "APPEARANCE";
type PlayMode = "LIST" | "SINGLE" | "SHUFFLE";
type WindowView = "main" | "mini-player" | "mini-desk" | "full-desk";

const primaryNavigation = [
  { id: "LIBRARY", label: "曲库总览", icon: Music },
  { id: "CALENDAR", label: "听歌日历", icon: Calendar },
  { id: "DIARY", label: "音乐日记", icon: BookOpen },
  { id: "APPEARANCE", label: "外观与播放", icon: Settings },
  { id: "ACCOUNTS", label: "音源与日志", icon: Settings },
] as const;

interface ScanResult { tracks: Track[]; added: number; skipped: number }
interface PreparedTrack { stream: ResolvedStream; play: boolean; record: boolean }

function loadPlaylists(): Playlist[] {
  try {
    return JSON.parse(localStorage.getItem("fn_playlists") || "[]");
  } catch {
    return [];
  }
}

function isTrack(value: unknown): value is Track {
  if (!value || typeof value !== "object") return false;
  const track = value as Partial<Track>;
  return typeof track.id === "string" && typeof track.source_id === "string"
    && typeof track.title === "string" && typeof track.artist === "string"
    && typeof track.cover_url === "string" && typeof track.quality_tag === "string"
    && typeof track.duration_ms === "number" && ["LOCAL", "BILI", "QQ", "NCM"].some((source) => source === track.source);
}

function downloadText(filename: string, text: string, type: string) {
  const url = URL.createObjectURL(new Blob([text], { type }));
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
interface UpdateInfo {
  current_version: string;
  latest_version: string;
  has_update: boolean;
  release_notes: string;
  download_url: string;
}

export default function App() {
  const [tab, setTab] = useState<Tab>("LIBRARY");
  const [monitorOpen, setMonitorOpen] = useState(false);

  const [query, setQuery] = useState("");
  const [sourceFilter, setSourceFilter] = useState<SourceFilter>(null);
  const [searchResults, setSearchResults] = useState<Track[]>([]);
  const [searching, setSearching] = useState(false);
  const searchRequest = useRef(0);
  const [collection, setCollection] = useState("search");
  const [playlists, setPlaylists] = useState(loadPlaylists);
  const [playlistDialog, setPlaylistDialog] = useState<"create" | "import" | null>(null);
  const [localTracks, setLocalTracks] = useState<Track[]>([]);
  const [libraryNotice, setLibraryNotice] = useState("");
  const [scanning, setScanning] = useState(false);
  const scanningRef = useRef(false);

  const [queue, setQueue] = useState<Track[]>([]);
  const [priorityCount, setPriorityCount] = useState(0);
  const [currentIndex, setCurrentIndex] = useState(-1);
  const [currentTrack, setCurrentTrack] = useState<Track | null>(null);
  const [isPlaying, setIsPlaying] = useState(false);
  const [positionMs, setPositionMs] = useState(0);
  const [durationMs, setDurationMs] = useState(0);
  const [volume, setVolume] = useState(0.85);
  const [lyrics, setLyrics] = useState<LyricLine[]>([]);
  const [playbackError, setPlaybackError] = useState("");
  const [loadingTrack, setLoadingTrack] = useState(false);
  const playRequest = useRef(0);
  const pendingSeek = useRef(0);
  const audioHasSource = useRef(false);
  const [panel, setPanel] = useState<"lyrics" | "queue">("lyrics");
  const [windowView, setWindowView] = useState<WindowView>("main");
  const [deskImmersive, setDeskImmersive] = useState(false);
  const [windowChanging, setWindowChanging] = useState(false);
  const windowChangingRef = useRef(false);
  const mini = windowView === "mini-player" || windowView === "mini-desk";
  const desk = windowView === "mini-desk" || windowView === "full-desk";
  const [appearance, setAppearance] = useState(readAppearance);
  const wallpaper = useAppearanceImage("wallpaper");
  const asciiImage = useAppearanceImage("ascii");

  const [favorites, setFavorites] = useState<Track[]>(() => {
    try { return JSON.parse(localStorage.getItem("fn_favorites") || "[]"); } catch { return []; }
  });
  const [history, setHistory] = useState(legacyHistory);
  const [historyReady, setHistoryReady] = useState(false);
  const [historyError, setHistoryError] = useState("");
  const [trackMenu, setTrackMenu] = useState<TrackMenuTarget | null>(null);
  const [sourcePicker, setSourcePicker] = useState<TrackMenuTarget | null>(null);
  const [trackNotice, setTrackNotice] = useState("");
  const noticeTimeout = useRef(0);
  const currentPlayback = useRef({ queue, currentIndex, currentTrack, priorityCount });
  currentPlayback.current = { queue, currentIndex, currentTrack, priorityCount };
  const [diaries, setDiaries] = useState<DiaryEntry[]>(() => {
    try { return JSON.parse(localStorage.getItem("fn_diaries") || "[]"); } catch { return []; }
  });
  const [draftSlice, setDraftSlice] = useState<{ track?: Track; ms?: number; lyric?: string } | null>(null);
  const [diaryDate, setDiaryDate] = useState(todayKey);
  const [editingDiary, setEditingDiary] = useState<DiaryEntry | null>(null);

  const [authMap, setAuthMap] = useState<Record<string, boolean>>({});
  const [cookieInput, setCookieInput] = useState<Record<string, string>>({});
  const [showManualCookie, setShowManualCookie] = useState(false);
  const [logs, setLogs] = useState<LogEntry[]>([]);
  const [copiedTip, setCopiedTip] = useState(false);
  const [playMode, setPlayMode] = useState<PlayMode>(() => {
    const mode = localStorage.getItem("fn_play_mode");
    return mode === "SINGLE" || mode === "SHUFFLE" ? mode : "LIST";
  });
  const [logLevel, setLogLevel] = useState("ALL");
  const [backupTip, setBackupTip] = useState('');
  const importInputRef = useRef<HTMLInputElement | null>(null);
  const [checkingUpdate, setCheckingUpdate] = useState(false);
  const [updateInfo, setUpdateInfo] = useState<UpdateInfo | null>(null);
  const [updateError, setUpdateError] = useState("");

  const handleCheckUpdate = async () => {
    setCheckingUpdate(true);
    setUpdateError("");
    try {
      const info = await invoke<UpdateInfo>("check_app_update");
      setUpdateInfo(info);
    } catch (err) {
      const msg = String(err);
      setUpdateError(msg);
      pushFrontendLog("ERROR", "UPDATE", `检查更新失败: ${msg}`);
    } finally {
      setCheckingUpdate(false);
    }
  };

  const handleOpenUpdateUrl = (url: string) => {
    invoke("open_external_url", { url }).catch((err) =>
      pushFrontendLog("ERROR", "UPDATE", `打开下载链接失败: ${String(err)}`)
    );
  };

  const audioRef = useRef<HTMLAudioElement | null>(null);
  const audioCtxRef = useRef<AudioContext | null>(null);
  const analyserRef = useRef<AnalyserNode | null>(null);
  const ridgelineRef = useRef<RidgelineHistory | null>(null);
  const ridgeline = (ridgelineRef.current ??= createRidgelineHistory());
  const ridgelineTrackIdRef = useRef<string | null>(null);

  const currentTrackId = currentTrack?.id ?? null;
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
  }, [isPlaying, ridgeline]);

  const ensureAudioAnalyser = () => {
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
  };

  const pushFrontendLog = (level: "INFO" | "WARN" | "ERROR", tag: string, message: string) => {
    invoke("append_frontend_log", { level, tag, message }).catch(() => {});
  };

  useEffect(() => {
    invoke<LogEntry[]>("get_logs").then(setLogs).catch(() => {});
    invoke<Record<string, boolean>>("get_auth_status").then(setAuthMap).catch(() => {});
    const unlistenPromise = listen<LogEntry>("fieldnote-log", (event) => {
      setLogs((prev) => [...prev.slice(-499), event.payload]);
    });
    return () => { unlistenPromise.then((fn) => fn()); };
  }, []);

  useEffect(() => {
    if (!("__TAURI_INTERNALS__" in window)) return;
    let live = true;
    invoke<Track[]>("local_tracks").then((rows) => {
      if (live && !scanningRef.current) setLocalTracks(rows);
    }).catch((error) => {
      if (live) setLibraryNotice(String(error));
    });
    const unlisten = getCurrentWebview().onDragDropEvent((event) => {
      if (live && event.payload.type === "drop") void importLocal(event.payload.paths);
    });
    return () => {
      live = false;
      unlisten.then((stop) => stop()).catch(() => {});
    };
  }, []);

  useEffect(() => { localStorage.setItem("fn_favorites", JSON.stringify(favorites)); }, [favorites]);
  useEffect(() => {
    let active = true;
    loadListeningHistory().then((saved) => { if (active) setHistory(saved); })
      .catch(() => { if (active) setHistoryError("听歌记录暂时无法读取。"); })
      .finally(() => { if (active) setHistoryReady(true); });
    return () => { active = false; };
  }, []);
  useEffect(() => () => window.clearTimeout(noticeTimeout.current), []);
  useEffect(() => { localStorage.setItem("fn_diaries", JSON.stringify(diaries)); }, [diaries]);
  useEffect(() => { localStorage.setItem("fn_playlists", JSON.stringify(playlists)); }, [playlists]);
  useEffect(() => { localStorage.setItem("fn_play_mode", playMode); }, [playMode]);
  useEffect(() => { localStorage.setItem("fn_appearance", JSON.stringify(appearance)); }, [appearance]);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (trackMenu || sourcePicker) return;
      if (e.code === "Escape" && !playlistDialog) {
        if (deskImmersive) {
          setDeskImmersive(false);
          return;
        }
        if (desk) {
          void changeWindow(mini ? "mini-player" : "main");
          return;
        }
        if (!mini && monitorOpen) {
          setMonitorOpen(false);
          return;
        }
      }
      const tag = (e.target as HTMLElement)?.tagName;
      if (tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT" || tag === "BUTTON" || tag === "SUMMARY" || playlistDialog) return;
      if (e.code === "Space") {
        e.preventDefault();
        togglePlay();
      } else if (e.code === "ArrowRight") {
        e.preventDefault();
        seekTo(Math.min(durationMs, positionMs + 15000));
      } else if (e.code === "ArrowLeft") {
        e.preventDefault();
        seekTo(Math.max(0, positionMs - 15000));
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  });

  const errorCount = useMemo(() => logs.filter((l) => l.level === "ERROR").length, [logs]);
  const visibleLogs = logs.filter((log) => logLevel === "ALL" || log.level === logLevel);
  const playlist = playlists.find((item) => item.id === collection);
  const tracks = collection === "search" ? searchResults : collection === "local" ? localTracks
    : collection === "favorites" ? favorites : playlist?.tracks ?? [];

  const activeLyricIdx = useMemo(() => {
    if (!lyrics.length) return -1;
    let idx = -1;
    for (let i = 0; i < lyrics.length; i++) {
      if (lyrics[i].time_ms <= positionMs + 300) idx = i;
      else break;
    }
    return idx;
  }, [lyrics, positionMs]);

  const handleSearch = async (filter = sourceFilter) => {
    const keyword = query.trim();
    const request = ++searchRequest.current;
    setCollection("search");
    setLibraryNotice("");
    if (!keyword) {
      setSearchResults([]);
      setSearching(false);
      return;
    }
    setSearching(true);
    try {
      const local = !filter || filter === "LOCAL"
        ? localTracks.filter((track) => (track.title + " " + track.artist).toLocaleLowerCase().includes(keyword.toLocaleLowerCase()))
        : [];
      const online = filter === "LOCAL" ? [] : await invoke<Track[]>("search_tracks", { keyword, sourceFilter: filter });
      if (request === searchRequest.current) setSearchResults([...local, ...online]);
    } catch (error) {
      if (request === searchRequest.current) {
        setSearchResults([]);
        setLibraryNotice(String(error));
      }
      pushFrontendLog("ERROR", "SEARCH", String(error));
    } finally {
      if (request === searchRequest.current) setSearching(false);
    }
  };

  function openCollection(id: string) {
    if (id !== collection) {
      searchRequest.current++;
      setSearching(false);
    }
    setCollection(id);
    setLibraryNotice("");
    setTab("LIBRARY");
  }

  async function importLocal(paths: string[]) {
    if (!paths.length || scanningRef.current) return;
    scanningRef.current = true;
    setScanning(true);
    searchRequest.current++;
    setSearching(false);
    setCollection("local");
    setTab("LIBRARY");
    setLibraryNotice("正在读取本地音频…");
    try {
      const result = await invoke<ScanResult>("import_local_paths", { paths });
      setLocalTracks(result.tracks);
      setLibraryNotice("已添加 " + result.added + " 首 · 跳过 " + result.skipped + " 项");
    } catch (error) {
      setLibraryNotice(String(error));
      pushFrontendLog("ERROR", "LOCAL", String(error));
    } finally {
      scanningRef.current = false;
      setScanning(false);
    }
  }

  async function pickLocal(folders: boolean) {
    try {
      const paths = await invoke<string[]>("pick_local_paths", { folders });
      await importLocal(paths);
    } catch (error) {
      setLibraryNotice(String(error));
    }
  }

  function savePlaylist(name: string, entries: Track[] = []) {
    const id = crypto.randomUUID();
    const tracks = Array.from(new Map(entries.map((track) => [track.id, track])).values());
    setPlaylists((lists) => [...lists, { id, name, tracks }]);
    setPlaylistDialog(null);
    openCollection(id);
  }

  const playFromList = async (list: Track[], idx: number, startMs = 0, priorityRemaining = 0, prepared?: PreparedTrack) => {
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
    setQueue(list);
    setPriorityCount(priorityRemaining);
    setCurrentIndex(idx);
    setCurrentTrack(t);
    setLyrics([]);
    setPositionMs(startMs);
    setDurationMs(t.duration_ms);

    invoke<LyricLine[]>("fetch_lyrics", { track: t })
      .then((lrc) => { if (request === playRequest.current) setLyrics(lrc); })
      .catch(() => {});

    try {
      const resolved = prepared?.stream ?? await invoke<ResolvedStream>("resolve_track_stream", {
        track: t, autoFallback: appearance.autoFallback,
      });
      if (request !== playRequest.current || !audio) return;
      const updatedTrack = { ...t, quality_tag: resolved.bitrate_tag };
      setCurrentTrack(updatedTrack);
      pendingSeek.current = startMs / 1000;
      audioHasSource.current = true;
      audio.src = resolved.proxy_url;
      audio.volume = volume;
      if (prepared?.play !== false) await audio.play();
      if (request !== playRequest.current) return;
      if (!prepared || prepared.record) {
        const now = new Date();
        const entry: PlayHistoryItem = {
          id: crypto.randomUUID(), track: updatedTrack, played_at: now.getTime(), date_key: todayKey(now), hour: now.getHours(),
        };
        void appendListeningHistory(entry).catch(() => {
          setHistoryError("听歌记录写入失败，新增记录可在本次会话导出备份。");
        }).then(() => setHistory((prev) => [entry, ...prev]));
      }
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
  };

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

  const playNext = () => {
    if (!queue.length) return;
    if (priorityCount > 0) {
      void playFromList(queue, currentIndex + 1, 0, priorityCount - 1);
      return;
    }
    if (playMode === "SHUFFLE" && queue.length > 1) {
      const next = Math.floor(Math.random() * (queue.length - 1));
      void playFromList(queue, currentIndex >= 0 && next >= currentIndex ? next + 1 : next);
      return;
    }
    void playFromList(queue, (currentIndex + 1) % queue.length);
  };

  const trackEnded = () => {
    const audio = audioRef.current;
    if (playMode === "SINGLE" && audio && audioHasSource.current) {
      audio.currentTime = 0;
      audio.play().catch((error) => setPlaybackError(String(error)));
    } else {
      playNext();
    }
  };

  function queueNext(track: Track) {
    setQueue((items) => {
      const next = [...items];
      next.splice(currentIndex + 1, 0, track);
      return next;
    });
    setPriorityCount((count) => count + 1);
    setPanel("queue");
  }

  function removeQueued(index: number) {
    if (index === currentIndex) return;
    setQueue((items) => items.filter((_, i) => i !== index));
    if (index < currentIndex) setCurrentIndex((i) => i - 1);
    if (index > currentIndex && index <= currentIndex + priorityCount) setPriorityCount((count) => count - 1);
  }

  async function applyWindowChange(action: () => Promise<void>) {
    if (windowChangingRef.current) return;
    windowChangingRef.current = true;
    setWindowChanging(true);
    try {
      await action();
    } catch (error) {
      setPlaybackError("窗口切换失败：" + String(error));
    } finally {
      windowChangingRef.current = false;
      setWindowChanging(false);
    }
  }

  async function changeWindow(view: WindowView) {
    if (view === windowView || windowChangingRef.current) return;
    const nextMini = view === "mini-player" || view === "mini-desk";
    if (nextMini === mini) {
      setDeskImmersive(false);
      setWindowView(view);
      return;
    }
    await applyWindowChange(async () => {
      await invoke("set_mini_player", { enabled: nextMini });
      setDeskImmersive(false);
      setWindowView(view);
    });
  }

  const cyclePlayMode = () => {
    setPlayMode((m) => (m === "LIST" ? "SINGLE" : m === "SINGLE" ? "SHUFFLE" : "LIST"));
  };

  const exportBackupJson = () => {
    if (!historyReady) return;
    const payload = {
      schema: "fieldnote-backup-v1",
      exported_at: new Date().toISOString(),
      favorites,
      history,
      diaries,
      playlists,
    };
    downloadText(`fieldnote-backup-${todayKey()}.json`, JSON.stringify(payload, null, 2), "application/json");
    pushFrontendLog("INFO", "BACKUP", `已导出数据备份 (${favorites.length}收藏 / ${history.length}记录 / ${diaries.length}日记)`);
    setBackupTip("已导出 JSON 备份");
    setTimeout(() => setBackupTip(""), 2200);
  };

  const importBackupJson = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = async () => {
      try {
        const data = JSON.parse(String(reader.result || "{}"));
        const lists: Array<[string, (entry: unknown) => boolean]> = [
          ["favorites", isTrack],
          ["history", (value) => {
            const entry = value as Partial<PlayHistoryItem> | null;
            return Boolean(entry && typeof entry.id === "string" && isTrack(entry.track)
              && typeof entry.date_key === "string" && typeof entry.played_at === "number" && typeof entry.hour === "number");
          }],
          ["diaries", (value) => {
            const entry = value as Partial<DiaryEntry> | null;
            return Boolean(entry && typeof entry.id === "string" && typeof entry.date_key === "string"
              && typeof entry.created_at === "number" && typeof entry.mood === "string"
              && typeof entry.content === "string" && (entry.track === undefined || isTrack(entry.track)));
          }],
          ["playlists", (value) => {
            const entry = value as Partial<Playlist> | null;
            return Boolean(entry && typeof entry.id === "string" && typeof entry.name === "string"
              && Array.isArray(entry.tracks) && entry.tracks.every(isTrack));
          }],
        ];
        if (data?.schema !== "fieldnote-backup-v1" || String(data.platform ?? "").startsWith("android")
          || !lists.some(([key]) => key in data)
          || lists.some(([key, valid]) => key in data && (!Array.isArray(data[key]) || !data[key].every(valid)))) {
          throw new Error("请选择有效的 Windows 版备份");
        }
        if (Array.isArray(data.history)) {
          await replaceListeningHistory(data.history);
          setHistory(data.history);
          setHistoryError("");
        }
        if (Array.isArray(data.favorites)) setFavorites(data.favorites);
        if (Array.isArray(data.diaries)) setDiaries(data.diaries);
        if (Array.isArray(data.playlists)) {
          setPlaylists(data.playlists);
          if (!["search", "favorites", "local"].includes(collection)) setCollection("search");
        }
        pushFrontendLog("INFO", "BACKUP", `成功导入备份文件: ${file.name}`);
        setBackupTip("导入成功！");
        setTimeout(() => setBackupTip(""), 2200);
      } catch (err) {
        setBackupTip(String(err));
        pushFrontendLog("ERROR", "BACKUP", `导入备份失败: ${String(err)}`);
      }
    };
    reader.onerror = () => setBackupTip("备份文件读取失败");
    reader.readAsText(file);
    e.target.value = "";
  };

  const playPrev = () => {
    if (!queue.length) return;
    void playFromList(queue, currentIndex < 0 ? queue.length - 1 : (currentIndex - 1 + queue.length) % queue.length);
  };

  const seekTo = (ms: number) => {
    const a = audioRef.current;
    if (!a || !audioHasSource.current || !Number.isFinite(a.duration)) return;
    a.currentTime = Math.max(0, Math.min(a.duration, ms / 1000));
    setPositionMs(a.currentTime * 1000);
  };

  const toggleFav = (t: Track) => {
    setFavorites((prev) =>
      prev.some((x) => x.id === t.id) ? prev.filter((x) => x.id !== t.id) : [t, ...prev]
    );
  };

  function showNotice(message: string) {
    window.clearTimeout(noticeTimeout.current);
    setTrackNotice(message);
    noticeTimeout.current = window.setTimeout(() => setTrackNotice(""), 2600);
  }

  const openTrackMenu: OpenTrackMenu = (event, track, queueIndex) => {
    event.preventDefault();
    const anchor = event.currentTarget.closest("button") ?? event.currentTarget.querySelector("button") ?? event.currentTarget;
    const rect = anchor.getBoundingClientRect();
    setTrackMenu({ track, queueIndex, anchor, x: event.clientX || rect.left, y: event.clientY || rect.bottom });
  };

  function closeTrackMenu(restoreFocus = true) {
    if (restoreFocus && trackMenu?.anchor.isConnected) trackMenu.anchor.focus();
    setTrackMenu(null);
  }

  function addTrackToPlaylist(id: string, track: Track) {
    setPlaylists((lists) => lists.map((list) => list.id === id && !list.tracks.some((item) => item.id === track.id)
      ? { ...list, tracks: [...list.tracks, track] } : list));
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

  async function switchTrackSource(target: TrackMenuTarget, candidate: Track) {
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

  const openNativeLogin = async (source: string) => {
    try {
      await invoke("open_login_window", { source });
    } catch (err) {
      pushFrontendLog("ERROR", "AUTH", `拉起 ${source} 登录窗口失败: ${String(err)}`);
    }
  };

  const captureNativeLogin = async (source: string) => {
    try {
      const ok = await invoke<boolean>("capture_login_cookies", { source });
      if (ok) {
        const updated = await invoke<Record<string, boolean>>("get_auth_status");
        setAuthMap(updated);
      }
    } catch (err) {
      pushFrontendLog("ERROR", "AUTH", `捕获 ${source} 凭证失败: ${String(err)}`);
    }
  };

  const saveSourceCookie = async (source: string) => {
    const val = cookieInput[source] || "";
    await invoke("save_cookie", { source, cookie: val });
    const updated = await invoke<Record<string, boolean>>("get_auth_status");
    setAuthMap(updated);
  };

  const logText = visibleLogs.map((l) => `[${l.time}] [${l.level}] [${l.tag}] ${l.message}`).join("\n");
  const copyLogs = async () => {
    try {
      await navigator.clipboard.writeText(logText);
      setCopiedTip(true);
      setTimeout(() => setCopiedTip(false), 1800);
    } catch (error) {
      pushFrontendLog("ERROR", "DIAGNOSTICS", "复制日志失败：" + String(error));
    }
  };

  const trayActions = useRef({ previous: playPrev, toggle: togglePlay, next: playNext });
  trayActions.current = { previous: playPrev, toggle: togglePlay, next: playNext };
  useEffect(() => {
    if (!("__TAURI_INTERNALS__" in window)) return;
    const unlisten = listen<keyof typeof trayActions.current>("fieldnote-media-action", ({ payload }) => {
      trayActions.current[payload]?.();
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
      play: () => { if (audioRef.current?.paused) trayActions.current.toggle(); },
      pause: () => audioRef.current?.pause(),
      previoustrack: () => trayActions.current.previous(),
      nexttrack: () => trayActions.current.next(),
      seekforward: ({ seekOffset }) => {
        if (audioRef.current) seekTo((audioRef.current.currentTime + (seekOffset ?? 15)) * 1000);
      },
      seekbackward: ({ seekOffset }) => {
        if (audioRef.current) seekTo((audioRef.current.currentTime - (seekOffset ?? 15)) * 1000);
      },
      seekto: ({ seekTime }) => { if (seekTime !== undefined) seekTo(seekTime * 1000); },
    };
    const actions = Object.keys(handlers) as MediaSessionAction[];
    for (const action of actions) {
      try { navigator.mediaSession.setActionHandler(action, handlers[action] ?? null); } catch { /* WebView capability */ }
    }
    return () => {
      for (const action of actions) {
        try { navigator.mediaSession.setActionHandler(action, null); } catch { /* WebView capability */ }
      }
    };
  }, []);

  const queueView = (
    <QueueView queue={queue} currentIndex={currentIndex} onPlay={(index) => void playFromList(queue, index)} onRemove={removeQueued}
      onTrackMenu={openTrackMenu} />
  );
  const playbackProgress = durationMs > 0 ? positionMs / durationMs : 0;

  return (
    <div className={"fn-app relative h-screen w-screen bg-canvas flex flex-col gap-3.5 overflow-hidden " + (desk ? "p-0" : mini ? "p-3" : "p-4")}
      data-theme={appearance.theme} data-frame={appearance.frame} data-lyrics={appearance.lyrics} data-playing={isPlaying}
      data-window-view={windowView}
      data-wallpaper={Boolean(wallpaper.url)}
      style={appearanceStyle(appearance)}>
      {!deskImmersive && <WindowChrome onError={showNotice} />}
      {wallpaper.url && !desk && (
        <div className="fn-wallpaper" aria-hidden="true">
          <img src={wallpaper.url} alt="" />
        </div>
      )}
      <audio
        ref={audioRef}
        crossOrigin="anonymous"
        onPlay={(event) => { if (audioHasSource.current) setIsPlaying(!event.currentTarget.paused); }}
        onPause={(event) => { if (event.currentTarget.paused) setIsPlaying(false); }}
        onLoadedMetadata={(event) => {
          const audio = event.currentTarget;
          if (!audioHasSource.current || !Number.isFinite(audio.duration)) return;
          setDurationMs(audio.duration * 1000);
          if (pendingSeek.current > 0) {
            audio.currentTime = Math.min(audio.duration, pendingSeek.current);
            pendingSeek.current = 0;
          }
        }}
        onTimeUpdate={(e) => {
          if (!audioHasSource.current) return;
          const a = e.currentTarget;
          setPositionMs(a.currentTime * 1000);
          if (a.duration && !Number.isNaN(a.duration)) setDurationMs(a.duration * 1000);
        }}
        onEnded={trackEnded}
        onError={() => {
          if (!audioHasSource.current) return;
          audioHasSource.current = false;
          setIsPlaying(false);
          setPlaybackError("音频无法播放。请重试，或检查文件格式和网络连接。");
          pushFrontendLog("ERROR", "AUDIO", "音频解码失败或音频流中断");
        }}
      />

      {desk ? (
        <DeskMode track={currentTrack} imageUrl={asciiImage.url} settings={appearance.ascii} isPlaying={isPlaying}
          compact={mini} immersive={deskImmersive} windowChanging={windowChanging} error={playbackError} positionMs={positionMs} durationMs={durationMs}
          currentLyric={lyrics[activeLyricIdx]?.text} nextLyric={lyrics[activeLyricIdx + 1]?.text}
          onRestore={() => void changeWindow("main")} onPlayer={() => void changeWindow("mini-player")}
          onResize={() => void changeWindow(mini ? "full-desk" : "mini-desk")}
          onImmersive={setDeskImmersive}
          onPrevious={playPrev} onToggle={togglePlay} onNext={playNext} onSeek={seekTo} />
      ) : mini ? (
        <CompactPlayer track={currentTrack} isPlaying={isPlaying} position={positionMs} duration={durationMs}
          mode={playMode} appearance={appearance} expanded={panel === "queue"} windowChanging={windowChanging}
          currentLyric={lyrics[activeLyricIdx]?.text} nextLyric={lyrics[activeLyricIdx + 1]?.text}
          error={playbackError} queue={queueView} onExpand={() => setPanel((value) => value === "queue" ? "lyrics" : "queue")}
          onRestore={() => void changeWindow("main")} onDesk={() => void changeWindow("mini-desk")}
          onPrevious={playPrev} onToggle={togglePlay} onNext={playNext}
          onMode={cyclePlayMode} onSeek={seekTo} />
      ) : <>
      {/* 全屏山脊监听台 OR 常规三栏控制台 */}
      {monitorOpen && currentTrack ? (
        <SpectralMonitor
          track={currentTrack}
          cover={appearance.cover}
          isPlaying={isPlaying}
          positionMs={positionMs}
          durationMs={durationMs}
          lyrics={lyrics}
          activeLyricIdx={activeLyricIdx}
          ridgelineRef={ridgelineRef}
          onClose={() => setMonitorOpen(false)}
          onTogglePlay={togglePlay}
          onPrev={playPrev}
          onNext={playNext}
          onSeek={seekTo}
          onSliceLyric={(lyricText, ms) => {
            setDiaryDate(todayKey());
            setEditingDiary(null);
            setDraftSlice({ track: currentTrack, ms, lyric: lyricText });
            setMonitorOpen(false);
            setTab("DIARY");
          }}
        />
      ) : (
        <div className="flex-1 flex gap-4 min-h-0">
          {/* 左侧导轨 */}
          <aside className="w-60 neu-raised rounded-3xl p-5 flex flex-col justify-between shrink-0">
            <div className="space-y-4 overflow-y-auto min-h-0 pr-1">
              <div>
                <h1 className="text-lg font-extrabold tracking-tight">FIELDNOTE MUSIC</h1>
                <p className="font-mono text-[10px] text-neutral-500 mt-0.5">AUDIO CONSOLE v{desktopVersion}</p>
              </div>

              <div className="neu-pressed rounded-full px-3.5 py-2 flex items-center justify-between">
                <div className="flex items-center gap-2">
                  {(["BILI", "NCM", "QQ"] as const).map((s) => (
                    <span
                      key={s}
                      title={`${s}: ${authMap[s] ? "已连接" : "未登录"}`}
                      className={`w-2.5 h-2.5 rounded-full ${
                        authMap[s] ? "bg-limeSignal shadow-[0_0_6px_#D4F542]" : "bg-coralSignal"
                      }`}
                    />
                  ))}
                </div>
                <span className="font-mono text-[10px] text-neutral-500">STATUS · LIVE</span>
              </div>

              <nav className="fn-primary-nav" aria-label="主导航"
                style={{ "--fn-nav-index": primaryNavigation.findIndex((item) => item.id === tab) } as React.CSSProperties}>
                <span className="fn-nav-slider" aria-hidden="true" />
                {primaryNavigation.map((item) => {
                  const Icon = item.icon;
                  return (
                    <button
                      type="button"
                      key={item.id}
                      aria-current={tab === item.id ? "page" : undefined}
                      onClick={() => item.id === "LIBRARY" ? openCollection("search") : setTab(item.id)}
                      className="fn-primary-nav-button flex w-full items-center justify-between px-4 text-sm font-medium"
                    >
                      <span className="flex items-center gap-2.5">
                        <Icon className="w-4 h-4" aria-hidden="true" />
                        {item.label}
                      </span>
                      {item.id === "ACCOUNTS" && errorCount > 0 && (
                        <span className="font-mono text-[10px] bg-coralSignal text-white px-1.5 py-0.5 rounded-full">
                          {errorCount}
                        </span>
                      )}
                    </button>
                  );
                })}
              </nav>

              <div className="pt-2 border-t border-neutral-300/60 space-y-1">
                <div className="flex items-center gap-1">
                  <p className="text-xs font-semibold text-neutral-500 mr-auto">歌单</p>
                  <button type="button" className="fn-button px-2" aria-label="新建歌单" onClick={() => setPlaylistDialog("create")}>
                    <Plus size={14} />新建
                  </button>
                  <button type="button" className="fn-button px-2" aria-label="导入在线歌单" onClick={() => setPlaylistDialog("import")}>
                    <Download size={14} />导入
                  </button>
                </div>
                <button className="fn-sidebar-row" aria-current={tab === "LIBRARY" && collection === "favorites" ? "page" : undefined}
                  onClick={() => openCollection("favorites")}>
                  <Heart size={14} className="text-coralSignal" /><span className="flex-1 truncate">我喜欢的音乐</span><span>{favorites.length}</span>
                </button>
                <button className="fn-sidebar-row" aria-current={tab === "LIBRARY" && collection === "local" ? "page" : undefined}
                  onClick={() => openCollection("local")}>
                  <FolderOpen size={14} /><span className="flex-1 truncate">本地音乐</span><span>{localTracks.length}</span>
                </button>
                {playlists.map((list) => (
                  <button key={list.id} className="fn-sidebar-row" title={list.name} aria-current={tab === "LIBRARY" && collection === list.id ? "page" : undefined}
                    onClick={() => openCollection(list.id)}>
                    <ListMusic size={14} /><span className="flex-1 truncate">{list.name}</span><span>{list.tracks.length}</span>
                  </button>
                ))}
              </div>
            </div>

            <div className="neu-pressed rounded-xl px-3 py-2 font-mono text-[10px] text-neutral-500 flex items-center justify-between">
              <span>WIN11 · TAURI v2</span>
              <span className="text-neutral-700 font-semibold">LOCAL PROXY</span>
            </div>
          </aside>

          {/* 中央主工作区 */}
          <main className="flex-1 flex flex-col gap-4 min-w-0 min-h-0">
            {tab === "LIBRARY" && (
              <LibraryView key={collection}
                collection={collection} playlist={playlist} playlists={playlists} tracks={tracks} favorites={favorites}
                activeId={currentTrack?.id} query={query} filter={sourceFilter} searching={searching}
                scanning={scanning} notice={libraryNotice}
                onQuery={setQuery} onFilter={(source) => { setSourceFilter(source); void handleSearch(source); }}
                onSearch={() => void handleSearch()} onScan={(folders) => void pickLocal(folders)}
                onPlay={(index) => void playFromList(tracks, index)} onTrackMenu={openTrackMenu} onFavorite={toggleFav} onQueueNext={queueNext}
                onAdd={addTrackToPlaylist}
                onMove={(id, track) => setPlaylists((lists) => lists.map((list) => {
                  if (list.id === collection) return { ...list, tracks: list.tracks.filter((item) => item.id !== track.id) };
                  if (list.id === id && !list.tracks.some((item) => item.id === track.id)) return { ...list, tracks: [...list.tracks, track] };
                  return list;
                }))}
                onRemove={(id, trackId) => setPlaylists((lists) => lists.map((list) =>
                  id === list.id ? { ...list, tracks: list.tracks.filter((track) => track.id !== trackId) } : list))}
                onRename={(name) => setPlaylists((lists) => lists.map((list) => list.id === collection ? { ...list, name } : list))}
                onDelete={() => { setPlaylists((lists) => lists.filter((list) => list.id !== collection)); openCollection("favorites"); }}
              />
            )}

            {tab === "APPEARANCE" && (
              <AppearanceSettings value={appearance} onChange={setAppearance} wallpaper={wallpaper} asciiImage={asciiImage} track={currentTrack} isPlaying={isPlaying}
                playbackProgress={playbackProgress} lyrics={lyrics} activeLyricIndex={activeLyricIdx}
                onSeek={seekTo} durationMs={durationMs} />
            )}

            {tab === "CALENDAR" && (
              <>
                {historyError && <p role="status" className="shrink-0 text-xs text-coralSignal">{historyError}</p>}
                <CalendarView
                  history={history}
                  diaries={diaries}
                  onPlayTrack={(track, positionMs) => playFromList([track], 0, positionMs)}
                  onTrackMenu={openTrackMenu}
                  onJumpToDiary={(date, entry) => {
                    setDraftSlice(null);
                    setDiaryDate(date);
                    setEditingDiary(entry ?? null);
                    setTab("DIARY");
                  }}
                />
              </>
            )}

            {tab === "DIARY" && (
              <DiaryView
                diaries={diaries}
                currentTrack={currentTrack}
                currentPositionMs={positionMs}
                currentLyric={activeLyricIdx >= 0 ? lyrics[activeLyricIdx]?.text || "" : ""}
                draftSlice={draftSlice}
                composeDate={diaryDate}
                editing={editingDiary}
                onClearDraftSlice={() => setDraftSlice(null)}
                onSaveDiary={(entry) => {
                  setDiaries((prev) => prev.some((item) => item.id === entry.id)
                    ? prev.map((item) => item.id === entry.id ? entry : item) : [entry, ...prev]);
                  setEditingDiary(null);
                }}
                onEditDiary={(entry) => {
                  setDraftSlice(null);
                  setDiaryDate(entry?.date_key ?? todayKey());
                  setEditingDiary(entry);
                }}
                onDeleteDiary={(id) => {
                  setDiaries((prev) => prev.filter((item) => item.id !== id));
                  if (editingDiary?.id === id) setEditingDiary(null);
                }}
                onPlaySlice={(t, ms) => playFromList([t], 0, ms || 0)}
              />
            )}

            {tab === "ACCOUNTS" && (
              <div className="flex-1 flex flex-col gap-4 min-h-0 overflow-y-auto pr-2">
                <div className="neu-raised rounded-3xl p-5 space-y-3">
                  <div className="flex items-center justify-between">
                    <h2 className="text-sm font-bold">音源账号授权（原生登录窗口 · 自动捕获凭证）</h2>
                    <button
                      onClick={() => setShowManualCookie((v) => !v)}
                      className="font-mono text-[11px] text-neutral-500 underline"
                    >
                      {showManualCookie ? "收起手动 Cookie" : "手动粘贴 Cookie"}
                    </button>
                  </div>
                  <div className="grid grid-cols-3 gap-3">
                    {(
                      [
                        { id: "BILI", name: "哔哩哔哩音频", hint: "SESSDATA · 192K DASH" },
                        { id: "NCM", name: "网易云音乐", hint: "MUSIC_U · 320K/FLAC" },
                        { id: "QQ", name: "QQ 音乐", hint: "qm_keyst · 桌面认证" },
                      ] as const
                    ).map((src) => (
                      <div key={src.id} className="neu-pressed rounded-2xl p-3.5 space-y-2.5">
                        <div className="flex items-center justify-between">
                          <span className="text-xs font-bold">{src.name}</span>
                          <span
                            className={`text-[10px] font-mono ${
                              authMap[src.id] ? "text-emerald-700 font-bold" : "text-coralSignal"
                            }`}
                          >
                            {authMap[src.id] ? "● ONLINE" : "● OFFLINE"}
                          </span>
                        </div>
                        <p className="font-mono text-[10px] text-neutral-500">{src.hint}</p>
                        <div className="flex gap-2">
                          <button
                            onClick={() => openNativeLogin(src.id)}
                            className="flex-1 bg-charcoal text-white text-xs py-1.5 rounded-xl flex items-center justify-center gap-1 hover:opacity-90"
                          >
                            <ExternalLink className="w-3 h-3" />
                            拉起登录
                          </button>
                          <button
                            onClick={() => captureNativeLogin(src.id)}
                            className="flex-1 neu-raised-sm text-charcoal text-xs font-semibold py-1.5 rounded-xl flex items-center justify-center gap-1"
                          >
                            <CheckCircle2 className="w-3 h-3 text-emerald-600" />
                            捕获凭证
                          </button>
                        </div>
                        {showManualCookie && (
                          <div className="flex gap-1.5 pt-1">
                            <input
                              value={cookieInput[src.id] || ""}
                              onChange={(e) => setCookieInput({ ...cookieInput, [src.id]: e.target.value })}
                              placeholder="手动粘贴 Cookie..."
                              className="flex-1 bg-raised rounded-lg px-2 py-1 text-[11px] outline-none"
                            />
                            <button
                              onClick={() => saveSourceCookie(src.id)}
                              className="bg-charcoal text-white text-[11px] px-2.5 rounded-lg"
                            >
                              存
                            </button>
                          </div>
                        )}
                      </div>
                    ))}
                  </div>
                </div>

                {/* 本地数据备份与跨端互通 */}
                <div className="neu-raised rounded-3xl px-5 py-3.5 flex items-center justify-between gap-4">
                  <div>
                    <p className="text-xs font-bold">本地数据与跨端备份 · LOCAL VAULT</p>
                    <p className="font-mono text-[11px] text-neutral-500 mt-0.5">
                      收藏 {favorites.length} 首 · 听歌记录 {history.length} 条 · 音乐日记 {diaries.length} 篇
                      {backupTip ? ` · ${backupTip}` : ""}
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    <input
                      ref={importInputRef}
                      type="file"
                      accept=".json"
                      onChange={importBackupJson}
                      className="hidden"
                    />
                    <button
                      onClick={exportBackupJson} disabled={!historyReady}
                      className="bg-charcoal text-white text-xs px-3.5 py-1.5 rounded-xl flex items-center gap-1.5 hover:opacity-90"
                    >
                      <Download className="w-3.5 h-3.5" />
                      导出数据备份 (JSON)
                    </button>
                    <button
                      onClick={() => importInputRef.current?.click()}
                      className="neu-raised-sm text-charcoal text-xs font-semibold px-3.5 py-1.5 rounded-xl flex items-center gap-1.5"
                    >
                      <Upload className="w-3.5 h-3.5" />
                      导入备份
                    </button>
                  </div>
                </div>
{/* 应用版本与更新检查 */}
                <div className="neu-raised rounded-3xl px-5 py-3.5 space-y-2.5">
                  <div className="flex items-center justify-between gap-4">
                    <div>
                      <p className="text-xs font-bold">应用版本与更新 · APP UPDATE</p>
                      <p className="font-mono text-[11px] text-neutral-500 mt-0.5">
                        当前版本 v{desktopVersion}
                        {updateError && <span className="text-coralSignal"> · {updateError}</span>}
                        {!updateError && updateInfo && (
                          updateInfo.has_update ? (
                            <span className="text-emerald-700 font-bold">
                              {" "}· 发现新版本 {updateInfo.latest_version}
                            </span>
                          ) : (
                            <span> · 已是最新版本 ({updateInfo.latest_version})</span>
                          )
                        )}
                      </p>
                    </div>
                    <div className="flex items-center gap-2">
                      {updateInfo?.has_update && (
                        <button
                          onClick={() => handleOpenUpdateUrl(updateInfo.download_url)}
                          className="bg-limeSignal text-charcoal text-xs font-bold px-3.5 py-1.5 rounded-xl flex items-center gap-1.5 hover:opacity-90"
                        >
                          <ExternalLink className="w-3.5 h-3.5" />
                          下载 {updateInfo.latest_version}
                        </button>
                      )}
                      <button
                        onClick={handleCheckUpdate}
                        disabled={checkingUpdate}
                        className="bg-charcoal text-white text-xs px-3.5 py-1.5 rounded-xl flex items-center gap-1.5 hover:opacity-90 disabled:opacity-50"
                      >
                        <RefreshCw className={`w-3.5 h-3.5 ${checkingUpdate ? "animate-spin" : ""}`} />
                        {checkingUpdate ? "检查中..." : "检查更新"}
                      </button>
                    </div>
                  </div>
                  {updateInfo?.has_update && updateInfo.release_notes && (
                    <div className="neu-pressed rounded-xl p-3 font-mono text-[11px] text-neutral-600 max-h-24 overflow-y-auto whitespace-pre-wrap">
                      {updateInfo.release_notes}
                    </div>
                  )}
                </div>
                {/* 实时运行日志与报错终端 */}
                <div className="flex-1 neu-raised rounded-3xl p-5 flex flex-col min-h-52 shrink-0">
                  <div className="flex flex-wrap gap-2 items-center justify-between mb-3">
                    <div className="flex items-center gap-2">
                      <Terminal className="w-4 h-4 text-charcoal" />
                      <h2 className="text-sm font-bold">诊断日志</h2>
                      <span className="font-mono text-[11px] text-neutral-500">
                        ({logs.length} 条 / {errorCount} 报错)
                      </span>
                    </div>
                    <div className="flex items-center gap-2">
                      <select className="fn-input py-1" aria-label="日志级别" value={logLevel} onChange={(event) => setLogLevel(event.target.value)}>
                        <option value="ALL">全部级别</option>
                        <option value="INFO">信息</option>
                        <option value="WARN">警告</option>
                        <option value="ERROR">错误</option>
                      </select>
                      <button
                        onClick={() => void copyLogs()}
                        disabled={!visibleLogs.length}
                        className="bg-charcoal text-white text-xs px-3 py-1.5 rounded-xl flex items-center gap-1.5"
                      >
                        <Copy className="w-3.5 h-3.5" />
                        {copiedTip ? "已复制" : "复制"}
                      </button>
                      <button className="fn-button" disabled={!visibleLogs.length}
                        onClick={() => downloadText("fieldnote-diagnostics-" + todayKey() + ".txt", logText, "text/plain;charset=utf-8")}>
                        <Download size={14} />导出
                      </button>
                      <button
                        onClick={() => {
                          invoke("clear_logs");
                          setLogs([]);
                        }}
                        className="neu-raised-sm text-xs px-3 py-1.5 rounded-xl flex items-center gap-1 text-neutral-600"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                        清空
                      </button>
                    </div>
                  </div>
                  <div className="flex-1 neu-pressed rounded-2xl p-3.5 overflow-y-auto font-mono text-xs space-y-1.5 select-text">
                    {visibleLogs.map((l, i) => (
                      <div key={i} className="leading-relaxed break-all">
                        <span className="text-neutral-400">[{l.time}]</span>{" "}
                        <span
                          className={
                            l.level === "ERROR"
                              ? "text-coralSignal font-bold"
                              : l.level === "WARN"
                              ? "text-amber-600 font-semibold"
                              : "text-emerald-700"
                          }
                        >
                          [{l.level}]
                        </span>{" "}
                        <span className="text-neutral-600">[{l.tag}]</span>{" "}
                        <span className="text-neutral-800">{l.message}</span>
                      </div>
                    ))}
                  </div>
                </div>
              </div>
            )}
          </main>

          {/* 右侧监听台：仅在曲库页显示 */}
          {tab === "LIBRARY" && (
            <aside className="w-60 lg:w-64 xl:w-80 neu-raised rounded-3xl p-4 flex flex-col gap-3 shrink-0 min-h-0">
              <button
                type="button"
                onClick={() => setMonitorOpen(true)}
                className="fn-ridgeline-preview relative rounded-2xl aspect-square w-full max-h-48 cursor-pointer shrink-0 disabled:cursor-default"
                aria-label="打开五频段山脊监听台"
                title="点击展开全屏山脊监听台"
                disabled={!currentTrack}
              >
                <SpectralRidgeline trackId={currentTrack?.id} isPlaying={isPlaying} progress={playbackProgress}
                  ridgelineRef={ridgelineRef} compact />
              </button>
              <div className="text-center">
                <p className="text-sm font-bold truncate">{currentTrack?.title ?? "等待播放"}</p>
                <p className="font-mono text-[11px] text-neutral-500 truncate mt-0.5">
                  {currentTrack ? `${currentTrack.artist} · ${currentTrack.quality_tag}` : "FIELDNOTE MONITOR"}
                </p>
              </div>
              <div className="flex gap-2 shrink-0">
                <button className="fn-button flex-1 justify-center" aria-pressed={panel === "lyrics"} onClick={() => setPanel("lyrics")}>歌词</button>
                <button className="fn-button flex-1 justify-center" aria-pressed={panel === "queue"} onClick={() => setPanel("queue")}>队列 {queue.length}</button>
              </div>
              {panel === "queue" ? (
                <div className="flex-1 neu-pressed rounded-xl p-2 overflow-y-auto">{queueView}</div>
              ) : (
                <LyricsPanel lyrics={lyrics} activeIndex={activeLyricIdx} isPlaying={isPlaying} onSeek={seekTo} />
              )}
            </aside>
          )}
        </div>
      )}

      {playbackError && <p role="alert" className="text-xs text-coralSignal truncate" title={playbackError}>{playbackError}</p>}
      {/* 底部悬浮深炭黑动态极光播控舱（点击空白/封面可展开全屏监听台） */}
      <footer
        onClick={() => currentTrack && setMonitorOpen((open) => !open)}
        className={`aurora-bar ${isPlaying ? "playing" : ""} h-[74px] rounded-2xl px-5 flex items-center gap-5 text-white shrink-0 cursor-pointer`}
      >
        <div className="w-40 xl:w-56 flex items-center gap-3 min-w-0 relative z-10"
          onContextMenu={(event) => { if (currentTrack) openTrackMenu(event, currentTrack, currentIndex); }}>
          <div className="w-11 h-11 rounded-xl bg-neutral-800 overflow-hidden shrink-0">
            {currentTrack?.cover_url && (
              <img
                src={currentTrack.cover_url}
                referrerPolicy="no-referrer"
                alt=""
                className="w-full h-full object-cover"
              />
            )}
          </div>
          <div className="min-w-0">
            <p className="text-sm font-semibold truncate">{currentTrack?.title ?? "Fieldnote Music"}</p>
            <p className="font-mono text-[10px] text-neutral-400 truncate">
              {currentTrack?.quality_tag ?? "READY"}
            </p>
          </div>
        </div>

        <div
          onClick={(e) => e.stopPropagation()}
          className="flex items-center gap-2.5 relative z-10"
        >
          <button onClick={playPrev} className="p-2 rounded-full hover:bg-white/10">
            <SkipBack className="w-4 h-4" />
          </button>
          <button
            onClick={togglePlay}
            aria-label={isPlaying ? "暂停" : "播放"}
            className="fn-play-control w-10 h-10 rounded-full bg-limeSignal text-charcoal flex items-center justify-center"
          >
            {isPlaying ? <Pause className="w-5 h-5" /> : <Play className="w-5 h-5 ml-0.5" />}
          </button>
          <button onClick={playNext} className="p-2 rounded-full hover:bg-white/10">
            <SkipForward className="w-4 h-4" />
          </button>
          <button
            onClick={() => seekTo(Math.min(durationMs, positionMs + 15000))}
            className="font-mono text-[11px] px-2.5 py-1 rounded-full bg-white/10 hover:bg-white/20"
          >
            +15s
          </button>
        </div>

        <div className="flex-1 flex items-center gap-3 relative z-10">
          <span className="font-mono text-[11px] text-neutral-300 tabular-nums w-11 text-right">
            {formatMs(positionMs)}
          </span>
          <div className="flex-1">
            <PlayerProgress
              appearance={appearance}
              seedKey={currentTrack?.id ?? "idle"}
              progress={playbackProgress}
              isPlaying={isPlaying}
              onSeek={(frac) => seekTo(frac * durationMs)}
            />
          </div>
          <span className="font-mono text-[11px] text-neutral-400 tabular-nums w-11">
            {formatMs(durationMs)}
          </span>
        </div>

        <div
          onClick={(e) => e.stopPropagation()}
          className="flex items-center gap-2 relative z-10"
        >
          <Volume2 className="w-4 h-4 text-neutral-400 shrink-0" />
          <input
            type="range"
            min={0}
            max={1}
            step={0.02}
            value={volume}
            onChange={(e) => {
              const v = parseFloat(e.target.value);
              setVolume(v);
              if (audioRef.current) audioRef.current.volume = v;
            }}
            aria-label="音量"
            className="w-16 xl:w-24 accent-[var(--fn-accent)] cursor-pointer"
          />
          <button
            onClick={() => { setTab("LIBRARY"); setMonitorOpen(false); setPanel("queue"); }}
            title="播放队列" aria-label="播放队列"
            className="p-1.5 rounded-lg hover:bg-white/10"
          ><ListMusic className="w-4 h-4" /></button>
          <button
            disabled={windowChanging}
            onClick={() => void changeWindow("mini-player")}
            title="置顶小窗 · 播控 / 桌搭" aria-label="置顶迷你播放器"
            className="p-1.5 rounded-lg hover:bg-white/10"
          ><PictureInPicture2 className="w-4 h-4" /></button>
          <button
            onClick={cyclePlayMode}
            title={playMode === "LIST" ? "列表循环" : playMode === "SINGLE" ? "单曲循环" : "随机播放"}
            className="p-1.5 rounded-lg hover:bg-white/10"
          >
            {playMode === "SINGLE" ? (
              <Repeat1 className="w-4 h-4 text-limeSignal" />
            ) : playMode === "SHUFFLE" ? (
              <Shuffle className="w-4 h-4 text-limeSignal" />
            ) : (
              <Repeat className="w-4 h-4 text-neutral-300" />
            )}
          </button>
          <button
            onClick={() => currentTrack && setMonitorOpen((open) => !open)}
            title={monitorOpen ? "折叠监听台" : "展开全屏监听台"}
            className="p-1.5 rounded-lg hover:bg-white/10"
          >
            {monitorOpen ? <Minimize2 className="w-4 h-4 text-limeSignal" /> : <Maximize2 className="w-4 h-4 text-neutral-300" />}
          </button>
        </div>
      </footer>
      </>}
      {playlistDialog && (
        <PlaylistDialog mode={playlistDialog} onClose={() => setPlaylistDialog(null)} onCreate={savePlaylist}
          onFolders={() => invoke<BiliFolder[]>("bili_favorite_folders")}
          onImport={async (source: OnlineSource, input: string) => {
            const imported = await invoke<ImportedPlaylist>("import_online_playlist", { source, input });
            if (!imported.tracks.length) throw new Error("歌单里没有可导入的曲目");
            savePlaylist(imported.name, imported.tracks);
          }} />
      )}
      {trackMenu && <TrackMenu key={`${trackMenu.track.id}:${trackMenu.x}:${trackMenu.y}`}
        target={trackMenu} playlists={playlists} favorite={favorites.some((track) => track.id === trackMenu.track.id)}
        onClose={closeTrackMenu}
        onFavorite={() => { toggleFav(trackMenu.track); closeTrackMenu(); }}
        onAdd={(id) => { addTrackToPlaylist(id, trackMenu.track); closeTrackMenu(); showNotice("已添加到歌单"); }}
        onCopy={(field) => { void copyTrack(trackMenu.track, field); closeTrackMenu(); }}
        onChangeSource={() => { setSourcePicker(trackMenu); closeTrackMenu(false); }} />}
      {sourcePicker && <SourcePicker track={sourcePicker.track}
        onClose={() => { if (sourcePicker.anchor.isConnected) sourcePicker.anchor.focus(); setSourcePicker(null); }}
        onApply={(candidate) => switchTrackSource(sourcePicker, candidate)} />}
      {trackNotice && <p className="fn-track-notice" role="status">{trackNotice}</p>}
    </div>
  );
}
