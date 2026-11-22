import React, { useEffect, useMemo, useRef, useState } from "react";
import { invoke } from "@tauri-apps/api/core";
import { listen } from "@tauri-apps/api/event";
import {
  Search,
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
} from "lucide-react";
import {
  DiaryEntry,
  LogEntry,
  LyricLine,
  PlayHistoryItem,
  ResolvedStream,
  Track,
  formatMs,
  todayKey,
} from "./types";
import { RidgelineProgress } from "./components/RidgelineProgress";
import { SpectralMonitor } from "./components/SpectralMonitor";
import { CalendarView } from "./components/CalendarView";
import { DiaryView } from "./components/DiaryView";

type Tab = "LIBRARY" | "CALENDAR" | "DIARY" | "ACCOUNTS";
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

  const [query, setQuery] = useState("迷星叫");
  const [sourceFilter, setSourceFilter] = useState<string | null>(null);
  const [tracks, setTracks] = useState<Track[]>([]);
  const [searching, setSearching] = useState(false);

  const [queue, setQueue] = useState<Track[]>([]);
  const [currentIndex, setCurrentIndex] = useState(-1);
  const [currentTrack, setCurrentTrack] = useState<Track | null>(null);
  const [isPlaying, setIsPlaying] = useState(false);
  const [positionMs, setPositionMs] = useState(0);
  const [durationMs, setDurationMs] = useState(0);
  const [volume, setVolume] = useState(0.85);
  const [lyrics, setLyrics] = useState<LyricLine[]>([]);

  const [favorites, setFavorites] = useState<Track[]>(() => {
    try { return JSON.parse(localStorage.getItem("fn_favorites") || "[]"); } catch { return []; }
  });
  const [history, setHistory] = useState<PlayHistoryItem[]>(() => {
    try { return JSON.parse(localStorage.getItem("fn_history") || "[]"); } catch { return []; }
  });
  const [diaries, setDiaries] = useState<DiaryEntry[]>(() => {
    try { return JSON.parse(localStorage.getItem("fn_diaries") || "[]"); } catch { return []; }
  });
  const [draftSlice, setDraftSlice] = useState<{ track?: Track; ms?: number; lyric?: string } | null>(null);

  const [authMap, setAuthMap] = useState<Record<string, boolean>>({});
  const [cookieInput, setCookieInput] = useState<Record<string, string>>({});
  const [showManualCookie, setShowManualCookie] = useState(false);
  const [logs, setLogs] = useState<LogEntry[]>([]);
  const [copiedTip, setCopiedTip] = useState(false);
  const [playMode, setPlayMode] = useState<'LIST' | 'SINGLE' | 'SHUFFLE'>('LIST');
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
  const [analyserNode, setAnalyserNode] = useState<AnalyserNode | null>(null);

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
        setAnalyserNode(analyser);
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

  useEffect(() => { localStorage.setItem("fn_favorites", JSON.stringify(favorites)); }, [favorites]);
  useEffect(() => { localStorage.setItem("fn_history", JSON.stringify(history)); }, [history]);
  useEffect(() => { localStorage.setItem("fn_diaries", JSON.stringify(diaries)); }, [diaries]);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      const tag = (e.target as HTMLElement)?.tagName;
      if (tag === "INPUT" || tag === "TEXTAREA") return;
      if (e.code === "Space") {
        e.preventDefault();
        togglePlay();
      } else if (e.code === "ArrowRight") {
        e.preventDefault();
        seekTo(Math.min(durationMs, positionMs + 15000));
      } else if (e.code === "ArrowLeft") {
        e.preventDefault();
        seekTo(Math.max(0, positionMs - 15000));
      } else if (e.code === "Escape" && monitorOpen) {
        setMonitorOpen(false);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [currentTrack, durationMs, positionMs, monitorOpen]);

  const errorCount = useMemo(() => logs.filter((l) => l.level === "ERROR").length, [logs]);

  const activeLyricIdx = useMemo(() => {
    if (!lyrics.length) return -1;
    let idx = -1;
    for (let i = 0; i < lyrics.length; i++) {
      if (lyrics[i].time_ms <= positionMs + 300) idx = i;
      else break;
    }
    return idx;
  }, [lyrics, positionMs]);

  const handleSearch = async (e?: React.FormEvent) => {
    e?.preventDefault();
    if (!query.trim()) return;
    setSearching(true);
    try {
      const res = await invoke<Track[]>("search_tracks", {
        keyword: query.trim(),
        sourceFilter,
      });
      setTracks(res);
    } catch (err) {
      pushFrontendLog("ERROR", "SEARCH", String(err));
    } finally {
      setSearching(false);
    }
  };

  const playFromList = async (list: Track[], idx: number, startMs = 0) => {
    const t = list[idx];
    if (!t) return;
    setQueue(list);
    setCurrentIndex(idx);
    setCurrentTrack(t);
    setLyrics([]);
    setPositionMs(startMs);
    setDurationMs(t.duration_ms);

    invoke<LyricLine[]>("fetch_lyrics", { track: t })
      .then((lrc) => setLyrics(lrc))
      .catch(() => {});

    try {
      const resolved = await invoke<ResolvedStream>("resolve_track_stream", { track: t });
      const updatedTrack = { ...t, quality_tag: resolved.bitrate_tag };
      setCurrentTrack(updatedTrack);
      if (audioRef.current) {
        ensureAudioAnalyser();
        audioRef.current.src = resolved.proxy_url;
        audioRef.current.volume = volume;
        if (startMs > 0) audioRef.current.currentTime = startMs / 1000;
        await audioRef.current.play();
        setIsPlaying(true);
      }
      // Record to listening calendar
      setHistory((prev) => [
        {
          id: `h_${Date.now()}`,
          track: updatedTrack,
          played_at: Date.now(),
          date_key: todayKey(),
          hour: new Date().getHours(),
        },
        ...prev.slice(0, 999),
      ]);
    } catch (err) {
      setIsPlaying(false);
      pushFrontendLog("ERROR", "AUDIO", `播放失败 (${t.title}): ${String(err)}`);
    }
  };

  const togglePlay = () => {
    const a = audioRef.current;
    if (!a || !currentTrack) return;
    if (a.paused) {
      ensureAudioAnalyser();
      a.play().then(() => setIsPlaying(true)).catch((e) => pushFrontendLog("ERROR", "AUDIO", String(e)));
    } else {
      a.pause();
      setIsPlaying(false);
    }
  };

  const playNext = () => {
    if (!queue.length) return;
    if (playMode === "SINGLE") {
      seekTo(0);
      audioRef.current?.play().then(() => setIsPlaying(true)).catch(() => {});
      return;
    }
    if (playMode === "SHUFFLE" && queue.length > 1) {
      let next = Math.floor(Math.random() * queue.length);
      if (next === currentIndex) next = (next + 1) % queue.length;
      playFromList(queue, next);
      return;
    }
    playFromList(queue, (currentIndex + 1) % queue.length);
  };

  const cyclePlayMode = () => {
    setPlayMode((m) => (m === "LIST" ? "SINGLE" : m === "SINGLE" ? "SHUFFLE" : "LIST"));
  };

  const exportBackupJson = () => {
    const payload = {
      schema: "fieldnote-backup-v1",
      exported_at: new Date().toISOString(),
      favorites,
      history,
      diaries,
    };
    const blob = new Blob([JSON.stringify(payload, null, 2)], { type: "application/json" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `fieldnote-backup-${todayKey()}.json`;
    a.click();
    URL.revokeObjectURL(url);
    pushFrontendLog("INFO", "BACKUP", `已导出数据备份 (${favorites.length}收藏 / ${history.length}记录 / ${diaries.length}日记)`);
    setBackupTip("已导出 JSON 备份");
    setTimeout(() => setBackupTip(""), 2200);
  };

  const importBackupJson = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const data = JSON.parse(String(reader.result || "{}"));
        if (Array.isArray(data.favorites)) setFavorites(data.favorites);
        if (Array.isArray(data.history)) setHistory(data.history);
        if (Array.isArray(data.diaries)) setDiaries(data.diaries);
        pushFrontendLog("INFO", "BACKUP", `成功导入备份文件: ${file.name}`);
        setBackupTip("导入成功！");
        setTimeout(() => setBackupTip(""), 2200);
      } catch (err) {
        pushFrontendLog("ERROR", "BACKUP", `导入备份失败: ${String(err)}`);
      }
    };
    reader.readAsText(file);
    e.target.value = "";
  };

  const playPrev = () => {
    if (!queue.length) return;
    playFromList(queue, (currentIndex - 1 + queue.length) % queue.length);
  };

  const seekTo = (ms: number) => {
    const a = audioRef.current;
    if (!a) return;
    a.currentTime = Math.max(0, ms / 1000);
    setPositionMs(ms);
  };

  const toggleFav = (t: Track) => {
    setFavorites((prev) =>
      prev.some((x) => x.id === t.id) ? prev.filter((x) => x.id !== t.id) : [t, ...prev]
    );
  };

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

  const copyAllLogs = async () => {
    const text = [
      "=== Fieldnote Music Desktop Diagnostics (Win11 v0.4.0) ===",
      `Count: ${logs.length} | Errors: ${errorCount}`,
      "",
      ...logs.map((l) => `[${l.time}] [${l.level}] [${l.tag}] ${l.message}`),
    ].join("\n");
    await navigator.clipboard.writeText(text);
    setCopiedTip(true);
    setTimeout(() => setCopiedTip(false), 1800);
  };

  return (
    <div className="h-screen w-screen bg-canvas flex flex-col p-4 gap-3.5 overflow-hidden">
      <audio
        ref={audioRef}
        crossOrigin="anonymous"
        onTimeUpdate={(e) => {
          const a = e.currentTarget;
          setPositionMs(a.currentTime * 1000);
          if (a.duration && !Number.isNaN(a.duration)) setDurationMs(a.duration * 1000);
        }}
        onEnded={playNext}
        onError={() => pushFrontendLog("ERROR", "AUDIO", `音频解码或网络流中断: ${currentTrack?.title ?? ""}`)}
      />

      {/* 全屏山脊监听台 OR 常规三栏控制台 */}
      {monitorOpen && currentTrack ? (
        <SpectralMonitor
          track={currentTrack}
          isPlaying={isPlaying}
          positionMs={positionMs}
          durationMs={durationMs}
          lyrics={lyrics}
          activeLyricIdx={activeLyricIdx}
          analyser={analyserNode}
          onClose={() => setMonitorOpen(false)}
          onTogglePlay={togglePlay}
          onPrev={playPrev}
          onNext={playNext}
          onSeek={seekTo}
          onSliceLyric={(lyricText, ms) => {
            setDraftSlice({ track: currentTrack, ms, lyric: lyricText });
            setMonitorOpen(false);
            setTab("DIARY");
          }}
        />
      ) : (
        <div className="flex-1 flex gap-4 min-h-0">
          {/* 左侧导轨 */}
          <aside className="w-60 neu-raised rounded-3xl p-5 flex flex-col justify-between shrink-0">
            <div className="space-y-5">
              <div>
                <h1 className="text-lg font-extrabold tracking-tight">FIELDNOTE MUSIC</h1>
                <p className="font-mono text-[10px] text-neutral-500 mt-0.5">AUDIO CONSOLE v0.4.0</p>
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

              <nav className="space-y-2">
                {[
                  { id: "LIBRARY" as Tab, label: "曲库总览", icon: Music },
                  { id: "CALENDAR" as Tab, label: "听歌日历", icon: Calendar },
                  { id: "DIARY" as Tab, label: "音乐日记", icon: BookOpen },
                  { id: "ACCOUNTS" as Tab, label: "音源与日志", icon: Settings },
                ].map((item) => {
                  const Icon = item.icon;
                  const active = tab === item.id;
                  return (
                    <button
                      key={item.id}
                      onClick={() => setTab(item.id)}
                      className={`w-full flex items-center justify-between px-4 py-2.5 rounded-2xl text-sm font-medium transition ${
                        active ? "bg-charcoal text-white shadow-md" : "text-neutral-600 hover:bg-recessed/70"
                      }`}
                    >
                      <span className="flex items-center gap-2.5">
                        <Icon className="w-4 h-4" />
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

              <div className="pt-2 border-t border-neutral-300/60">
                <p className="text-xs font-semibold text-neutral-500 mb-2">本地混合歌单</p>
                <button
                  onClick={() => {
                    setTab("LIBRARY");
                    setTracks(favorites);
                  }}
                  className="w-full text-left px-3 py-2 rounded-xl text-sm flex items-center justify-between hover:bg-recessed/70"
                >
                  <span className="flex items-center gap-2">
                    <Heart className="w-3.5 h-3.5 text-coralSignal" />
                    我喜欢的音乐
                  </span>
                  <span className="font-mono text-xs text-neutral-400">{favorites.length}</span>
                </button>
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
              <>
                <form onSubmit={handleSearch} className="neu-pressed rounded-2xl px-4 py-2 flex items-center gap-3">
                  <Search className="w-4 h-4 text-neutral-500" />
                  <input
                    value={query}
                    onChange={(e) => setQuery(e.target.value)}
                    placeholder="搜索 B站音频 / 网易云..."
                    className="flex-1 bg-transparent outline-none text-sm"
                  />
                  <button
                    type="submit"
                    className="bg-charcoal text-white text-xs font-medium px-4 py-1.5 rounded-xl hover:opacity-90"
                  >
                    {searching ? "检索中..." : "搜索"}
                  </button>
                </form>

                <div className="flex items-center gap-2">
                  {[
                    { key: null, label: "全部" },
                    { key: "BILI", label: "B站音频" },
                    { key: "NCM", label: "网易云" },
                  ].map((f) => (
                    <button
                      key={String(f.key)}
                      onClick={() => setSourceFilter(f.key)}
                      className={`px-4 py-1.5 rounded-full text-xs font-medium transition ${
                        sourceFilter === f.key ? "bg-charcoal text-white" : "neu-raised-sm text-neutral-600"
                      }`}
                    >
                      {f.label}
                    </button>
                  ))}
                </div>

                <div className="flex-1 neu-raised rounded-3xl p-5 flex flex-col min-h-0">
                  <div className="flex items-center justify-between mb-3">
                    <h2 className="text-sm font-bold">聚合曲目列表</h2>
                    <span className="font-mono text-xs text-neutral-500 tabular-nums">
                      {String(tracks.length).padStart(2, "0")} TRACKS
                    </span>
                  </div>
                  <div className="flex-1 overflow-y-auto space-y-2 pr-1">
                    {tracks.length === 0 ? (
                      <div className="h-full flex items-center justify-center text-sm text-neutral-400">
                        输入歌名按回车搜索（支持 B 站 DASH 与网易云自动换源）
                      </div>
                    ) : (
                      tracks.map((t, idx) => {
                        const active = currentTrack?.id === t.id;
                        const isFav = favorites.some((f) => f.id === t.id);
                        return (
                          <div
                            key={t.id}
                            onClick={() => playFromList(tracks, idx)}
                            className={`flex items-center gap-3 px-3.5 py-2.5 rounded-2xl cursor-pointer transition ${
                              active ? "neu-pressed" : "hover:bg-recessed/50"
                            }`}
                          >
                            <span
                              className={`w-2 h-2 rounded-full shrink-0 ${
                                active ? "bg-limeSignal shadow-[0_0_6px_#D4F542]" : "bg-neutral-300"
                              }`}
                            />
                            <div className="flex-1 min-w-0">
                              <p className="text-sm font-medium truncate">{t.title}</p>
                              <div className="flex items-center gap-2 mt-0.5">
                                <span className="font-mono text-[10px] px-1.5 py-0.5 rounded bg-recessed text-neutral-600">
                                  {t.source}
                                </span>
                                <span className="text-xs text-neutral-500 truncate">{t.artist}</span>
                              </div>
                            </div>
                            <span className="font-mono text-xs text-neutral-500 tabular-nums">
                              {formatMs(t.duration_ms)}
                            </span>
                            <button
                              onClick={(e) => {
                                e.stopPropagation();
                                toggleFav(t);
                              }}
                              className="p-1.5 rounded-lg hover:bg-recessed"
                            >
                              <Heart
                                className={`w-4 h-4 ${
                                  isFav ? "fill-coralSignal text-coralSignal" : "text-neutral-400"
                                }`}
                              />
                            </button>
                          </div>
                        );
                      })
                    )}
                  </div>
                </div>
              </>
            )}

            {tab === "CALENDAR" && (
              <CalendarView
                history={history}
                diaries={diaries}
                onPlayTrack={(t) => playFromList([t], 0)}
                onJumpToDiary={() => setTab("DIARY")}
              />
            )}

            {tab === "DIARY" && (
              <DiaryView
                diaries={diaries}
                currentTrack={currentTrack}
                currentPositionMs={positionMs}
                currentLyric={activeLyricIdx >= 0 ? lyrics[activeLyricIdx]?.text || "" : ""}
                draftSlice={draftSlice}
                onClearDraftSlice={() => setDraftSlice(null)}
                onAddDiary={(entry) => setDiaries((prev) => [entry, ...prev])}
                onDeleteDiary={(id) => setDiaries((prev) => prev.filter((x) => x.id !== id))}
                onPlaySlice={(t, ms) => playFromList([t], 0, ms || 0)}
              />
            )}

            {tab === "ACCOUNTS" && (
              <div className="flex-1 flex flex-col gap-4 min-h-0">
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
                      onClick={exportBackupJson}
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
                        当前版本 v0.4.0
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
                <div className="flex-1 neu-raised rounded-3xl p-5 flex flex-col min-h-0">
                  <div className="flex items-center justify-between mb-3">
                    <div className="flex items-center gap-2">
                      <Terminal className="w-4 h-4 text-charcoal" />
                      <h2 className="text-sm font-bold">系统诊断与运行日志 · DIAGNOSTICS</h2>
                      <span className="font-mono text-[11px] text-neutral-500">
                        ({logs.length} 条 / {errorCount} 报错)
                      </span>
                    </div>
                    <div className="flex items-center gap-2">
                      <button
                        onClick={copyAllLogs}
                        className="bg-charcoal text-white text-xs px-3 py-1.5 rounded-xl flex items-center gap-1.5"
                      >
                        <Copy className="w-3.5 h-3.5" />
                        {copiedTip ? "已复制日志" : "复制完整日志"}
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
                    {logs.map((l, i) => (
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
            <aside className="w-80 neu-raised rounded-3xl p-5 flex flex-col gap-4 shrink-0 min-h-0">
              <div
                onClick={() => currentTrack && setMonitorOpen(true)}
                className="neu-pressed rounded-2xl p-2.5 aspect-square w-full flex items-center justify-center overflow-hidden cursor-pointer"
                title="点击展开全屏山脊监听台"
              >
                {currentTrack?.cover_url ? (
                  <img
                    src={currentTrack.cover_url}
                    referrerPolicy="no-referrer"
                    alt={currentTrack.title}
                    className="w-full h-full object-cover rounded-xl"
                  />
                ) : (
                  <span className="font-mono text-xs text-neutral-400">NO SIGNAL</span>
                )}
              </div>
              <div className="text-center">
                <p className="text-sm font-bold truncate">{currentTrack?.title ?? "等待播放"}</p>
                <p className="font-mono text-[11px] text-neutral-500 truncate mt-0.5">
                  {currentTrack ? `${currentTrack.artist} · ${currentTrack.quality_tag}` : "FIELDNOTE MONITOR"}
                </p>
              </div>
              <div className="flex-1 neu-pressed dot-matrix rounded-2xl p-4 overflow-y-auto space-y-2.5 text-center">
                {lyrics.length === 0 ? (
                  <p className="text-xs text-neutral-400 mt-10">暂无同步歌词</p>
                ) : (
                  lyrics.map((line, i) => (
                    <p
                      key={`${line.time_ms}-${i}`}
                      onClick={() => seekTo(line.time_ms)}
                      className={`cursor-pointer transition ${
                        i === activeLyricIdx
                          ? "text-sm font-bold text-charcoal"
                          : "text-xs text-neutral-400 hover:text-neutral-600"
                      }`}
                    >
                      {line.text}
                    </p>
                  ))
                )}
              </div>
            </aside>
          )}
        </div>
      )}

      {/* 底部悬浮深炭黑动态极光播控舱（点击空白/封面可展开全屏监听台） */}
      <footer
        onClick={() => currentTrack && setMonitorOpen((v) => !v)}
        className={`aurora-bar ${isPlaying ? "playing" : ""} h-[74px] rounded-2xl px-5 flex items-center gap-5 text-white shrink-0 cursor-pointer`}
      >
        <div className="w-56 flex items-center gap-3 min-w-0 relative z-10">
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
            className="w-10 h-10 rounded-full bg-limeSignal text-charcoal flex items-center justify-center hover:scale-105 transition"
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
            <RidgelineProgress
              seedKey={currentTrack?.id ?? "idle"}
              progress={durationMs > 0 ? positionMs / durationMs : 0}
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
          className="flex items-center gap-2.5 w-44 relative z-10"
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
            className="w-full accent-[#D4F542] cursor-pointer"
          />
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
            onClick={() => currentTrack && setMonitorOpen((v) => !v)}
            title={monitorOpen ? "折叠监听台" : "展开全屏监听台"}
            className="p-1.5 rounded-lg hover:bg-white/10"
          >
            {monitorOpen ? <Minimize2 className="w-4 h-4 text-limeSignal" /> : <Maximize2 className="w-4 h-4 text-neutral-300" />}
          </button>
        </div>
      </footer>
    </div>
  );
}
