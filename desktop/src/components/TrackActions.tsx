import { invoke } from "@tauri-apps/api/core";
import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { sourceNames } from "../trackActions";
import { formatMs, type OnlineSource, type Playlist, type Track } from "../types";

export interface TrackMenuTarget {
  track: Track;
  x: number;
  y: number;
  anchor: HTMLElement;
  queueIndex?: number;
}

export function TrackMenu({ target, playlists, favorite, onClose, onFavorite, onAdd, onCopy, onChangeSource }: {
  target: TrackMenuTarget;
  playlists: Playlist[];
  favorite: boolean;
  onClose: (restoreFocus?: boolean) => void;
  onFavorite: () => void;
  onAdd: (id: string) => void;
  onCopy: (field: "title" | "source") => void;
  onChangeSource: () => void;
}) {
  const [showPlaylists, setShowPlaylists] = useState(false);
  const menu = useRef<HTMLDivElement>(null);
  const close = useRef(onClose);
  close.current = onClose;

  useLayoutEffect(() => {
    const node = menu.current;
    if (!node) return;
    const { width, height } = node.getBoundingClientRect();
    node.style.left = `${Math.max(6, Math.min(target.x, window.innerWidth - width - 6))}px`;
    node.style.top = `${Math.max(6, Math.min(target.y, window.innerHeight - height - 6))}px`;
    (node.querySelector<HTMLButtonElement>("[role=menuitem]:not(:disabled)") ?? node).focus();
  }, [target, showPlaylists]);

  useEffect(() => {
    const outside = (event: Event) => { if (!menu.current?.contains(event.target as Node)) close.current(false); };
    const resize = () => close.current(false);
    window.addEventListener("pointerdown", outside, true);
    window.addEventListener("resize", resize);
    return () => {
      window.removeEventListener("pointerdown", outside, true);
      window.removeEventListener("resize", resize);
    };
  }, []);

  return (
    <div ref={menu} role="menu" aria-label={showPlaylists ? "选择歌单" : "歌曲操作"} tabIndex={-1} className="fn-track-menu"
      onKeyDown={(event) => {
        event.stopPropagation();
        if (event.key === "Escape") { onClose(); return; }
        if (event.key === "Tab") { onClose(); return; }
        if (!["ArrowDown", "ArrowUp", "Home", "End"].includes(event.key)) return;
        event.preventDefault();
        const items = [...event.currentTarget.querySelectorAll<HTMLButtonElement>("[role=menuitem]:not(:disabled)")];
        if (items.length === 0) return;
        const current = items.indexOf(document.activeElement as HTMLButtonElement);
        const next = event.key === "Home" ? 0 : event.key === "End" ? items.length - 1
          : (current + (event.key === "ArrowDown" ? 1 : -1) + items.length) % items.length;
        items[next].focus();
      }}>
      {showPlaylists ? (
        <>
          <button type="button" role="menuitem" onClick={() => setShowPlaylists(false)}>← 歌曲操作</button>
          {playlists.length === 0 && <p className="px-2.5 py-2 text-xs text-neutral-500">请先新建歌单</p>}
          {playlists.map((list) => (
            <button key={list.id} type="button" role="menuitem" title={list.name}
              disabled={list.tracks.some((track) => track.id === target.track.id)} onClick={() => onAdd(list.id)}>{list.name}</button>
          ))}
        </>
      ) : (
        <>
          <button type="button" role="menuitem" onClick={onFavorite}>{favorite ? "取消喜欢" : "喜欢歌曲"}</button>
          <button type="button" role="menuitem" onClick={() => setShowPlaylists(true)}>添加到歌单 ›</button>
          <button type="button" role="menuitem" onClick={() => onCopy("title")}>复制歌名</button>
          <button type="button" role="menuitem" onClick={() => onCopy("source")}>{target.track.source === "LOCAL" ? "复制文件路径" : "复制音源链接"}</button>
          <button type="button" role="menuitem" onClick={onChangeSource}>手动换源</button>
        </>
      )}
    </div>
  );
}

export function SourcePicker({ track, onClose, onApply }: {
  track: Track;
  onClose: () => void;
  onApply: (candidate: Track) => Promise<void>;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [input, setInput] = useState(`${track.title} ${track.artist === "未知歌手" ? "" : track.artist}`.trim());
  const [search, setSearch] = useState<{ query: string; source: OnlineSource | null }>({ query: input, source: null });
  const [results, setResults] = useState<Track[]>([]);
  const [waiting, setWaiting] = useState(true);
  const [applying, setApplying] = useState(false);
  const [error, setError] = useState("");

  useLayoutEffect(() => {
    if (dialog.current && !dialog.current.open) dialog.current.showModal();
  }, []);

  useEffect(() => {
    let active = true;
    setWaiting(true);
    setError("");
    invoke<Track[]>("search_tracks", { keyword: search.query, sourceFilter: search.source })
      .then((rows) => {
        if (active) setResults([...new Map(rows.filter((row) => row.id !== track.id).map((row) => [row.id, row])).values()]);
      })
      .catch(() => { if (active) { setResults([]); setError("搜索音源失败，请重试。"); } })
      .finally(() => { if (active) setWaiting(false); });
    return () => { active = false; };
  }, [search, track.id]);

  function close() {
    dialog.current?.close();
    onClose();
  }

  async function apply(candidate: Track) {
    if (applying) return;
    setApplying(true);
    setError("");
    try {
      await onApply(candidate);
      close();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : String(cause));
      setApplying(false);
    }
  }

  return (
    <dialog ref={dialog} aria-labelledby="source-picker-title" className="fn-source-picker"
      onCancel={(event) => { event.preventDefault(); if (!applying) close(); }} onKeyDown={(event) => event.stopPropagation()}>
      <div className="flex max-h-[76vh] flex-col gap-3 p-5">
        <header className="flex items-center justify-between gap-3">
          <h2 id="source-picker-title" className="text-sm font-bold">手动换源</h2>
          <button className="fn-button" type="button" disabled={applying} onClick={close}>关闭</button>
        </header>
        <form className="flex flex-wrap gap-2" onSubmit={(event) => {
          event.preventDefault(); if (input.trim()) setSearch({ ...search, query: input.trim() });
        }}>
          <input className="fn-input min-w-0 flex-1" aria-label="搜索候选音源" value={input} disabled={applying} onChange={(event) => setInput(event.target.value)} />
          <select className="fn-input" aria-label="候选音源平台" value={search.source ?? ""} disabled={applying}
            onChange={(event) => setSearch({ query: input.trim() || search.query, source: (event.target.value || null) as OnlineSource | null })}>
            <option value="">全部平台</option>
            {Object.entries(sourceNames).map(([key, name]) => <option key={key} value={key}>{name}</option>)}
          </select>
          <button type="submit" className="fn-button" disabled={applying || !input.trim()}>搜索</button>
        </form>
        {error && <p role="alert" className="text-xs text-coralSignal">{error}</p>}
        {waiting || applying ? <p role="status" className="text-xs text-neutral-500">{applying ? "正在检查选中的音源…" : "正在搜索…"}</p> : (
          <div className="min-h-0 flex-1 space-y-3 overflow-y-auto">
            {results.length === 0 && <p className="text-xs text-neutral-500">暂无候选，可以修改关键词或平台。</p>}
            {(Object.keys(sourceNames) as OnlineSource[]).map((source) => {
              const candidates = results.filter((row) => row.source === source);
              if (!candidates.length) return null;
              return <section key={source} className="space-y-1">
                <h3 className="text-xs font-bold">{sourceNames[source]}</h3>
                {candidates.map((row) => <button type="button" key={row.id} className="fn-sidebar-row" onClick={() => void apply(row)}>
                  <span className="min-w-0 flex-1"><strong className="block truncate">{row.title}</strong><span className="block truncate text-neutral-500">{row.artist}</span></span>
                  {row.duration_ms > 0 && <span className="font-mono">{formatMs(row.duration_ms)}</span>}
                  <span>使用</span>
                </button>)}
              </section>;
            })}
          </div>
        )}
      </div>
    </dialog>
  );
}
