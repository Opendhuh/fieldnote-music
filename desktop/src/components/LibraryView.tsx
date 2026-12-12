import { useState } from "react";
import { Download, FolderOpen, Heart, ListPlus, Music, Plus, Search, Trash2, Play, Tv, Disc3 } from "lucide-react";
import { formatMs, OnlineSource, Playlist, Track } from "../types";
import { TrackCover } from "./TrackCover";
import type { OpenTrackMenu } from "../trackActions";

export type SourceFilter = Track["source"] | null;

const sourceIcons = { BILI: Tv, LOCAL: FolderOpen, NCM: Disc3, QQ: Music };
const sources: { value: SourceFilter; label: string }[] = [
  { value: null, label: "全部" },
  { value: "BILI", label: "B 站" },
  { value: "NCM", label: "网易云" },
  { value: "QQ", label: "QQ 音乐" },
  { value: "LOCAL", label: "本地" },
];

interface LibraryProps {
  collection: string;
  playlist?: Playlist;
  playlists: Playlist[];
  tracks: Track[];
  favorites: Track[];
  activeId?: string;
  query: string;
  filter: SourceFilter;
  searching: boolean;
  scanning: boolean;
  notice: string;
  onQuery: (value: string) => void;
  onFilter: (filter: SourceFilter) => void;
  onSearch: () => void;
  onScan: (folders: boolean) => void;
  onPlay: (index: number) => void;
  onTrackMenu: OpenTrackMenu;
  onFavorite: (track: Track) => void;
  onQueueNext: (track: Track) => void;
  onAdd: (playlistId: string, track: Track) => void;
  onMove: (playlistId: string, track: Track) => void;
  onRemove: (playlistId: string, trackId: string) => void;
  onRename: (name: string) => void;
  onDelete: () => void;
}

export function LibraryView(props: LibraryProps) {
  const [addingTrack, setAddingTrack] = useState<string | null>(null);
  const [moving, setMoving] = useState(false);
  const [renaming, setRenaming] = useState(false);
  const [newName, setNewName] = useState("");
  const [deleting, setDeleting] = useState(false);
  const local = props.collection === "local";
  const search = props.collection === "search";
  const localSearch = search && props.filter === "LOCAL";
  const title = props.playlist?.name ?? (local ? "本地音乐" : search ? "聚合曲目列表" : "我喜欢的音乐");
  const favorites = new Set(props.favorites.map((track) => track.id));

  return (
    <div className="fn-library neu-raised">
      <form onSubmit={(event) => { event.preventDefault(); props.onSearch(); }} className="fn-search flex items-center gap-3">
        <label className="neu-pressed flex items-center gap-3 flex-1 min-w-0">
          <Search className="w-4 h-4 text-neutral-500" />
          <input value={props.query} onChange={(event) => props.onQuery(event.target.value)}
            aria-label="搜索曲库" placeholder="搜索歌曲、歌手或文件名" className="flex-1 min-w-0 bg-transparent outline-none text-sm" />
        </label>
        <button type="submit" className="bg-charcoal text-white text-xs px-4 py-1.5 rounded-xl">
          {props.searching ? "搜索中…" : "搜索"}
        </button>
      </form>
      {!local && (
        <div className="fn-filters" aria-label="音源筛选">
          {sources.map(({ value, label }) => {
            const Icon = value && sourceIcons[value];
            return (
              <button key={label} type="button" aria-pressed={value === props.filter} onClick={() => props.onFilter(value)}
                className={"px-3 py-1.5 rounded-full text-xs " + (value === props.filter ? "bg-charcoal text-white" : "neu-raised-sm")}>
                {Icon ? <Icon size={15} /> : <i className="fn-led" />}{label}
              </button>
            );
          })}
        </div>
      )}

      <section className="flex-1 flex flex-col min-h-0">
        <div className="fn-list-head flex flex-wrap items-center gap-2">
          <h2 className="text-lg font-bold truncate">{title}</h2>
          <span className="text-xs text-neutral-500 mr-auto">({props.tracks.length} 首)</span>
          {!!props.tracks.length && <button className="fn-button fn-play-all" onClick={() => props.onPlay(0)}>
            <Play size={13} fill="currentColor" />全部播放
          </button>}
          {(local || localSearch) && (
            <>
              <button className="fn-button" disabled={props.scanning} onClick={() => props.onScan(false)}><Plus size={14} />添加文件</button>
              <button className="fn-button" disabled={props.scanning} onClick={() => props.onScan(true)}><FolderOpen size={14} />添加文件夹</button>
            </>
          )}
          {props.playlist && (
            <>
              <button className="fn-button" onClick={() => { setNewName(title); setRenaming(true); setDeleting(false); }}>重命名</button>
              <button className="fn-button" onClick={() => { setDeleting(true); setRenaming(false); }}><Trash2 size={14} />删除</button>
            </>
          )}
        </div>
        {props.notice && <p role="status" className="text-xs text-neutral-600 mb-3">{props.notice}</p>}
        {renaming && (
          <form className="flex gap-2 mb-3" onSubmit={(event) => {
            event.preventDefault();
            if (newName.trim()) { props.onRename(newName.trim()); setRenaming(false); }
          }}>
            <input autoFocus maxLength={80} aria-label="歌单名称" className="fn-input min-w-0 flex-1" value={newName} onChange={(event) => setNewName(event.target.value)} />
            <button type="submit" className="fn-button">保存</button>
            <button type="button" className="fn-button" onClick={() => setRenaming(false)}>取消</button>
          </form>
        )}
        {deleting && (
          <div className="flex items-center gap-2 mb-3">
            <span className="text-xs">删除「{title}」？</span>
            <button className="fn-button text-coralSignal" onClick={props.onDelete}>确认删除</button>
            <button className="fn-button" onClick={() => setDeleting(false)}>取消</button>
          </div>
        )}
        <ul className="fn-tracks flex-1 overflow-y-auto">
          {props.tracks.length === 0 && (
            <li className="text-sm text-neutral-500 p-5 text-center">
              {local ? "请选择音频文件，或将文件或文件夹拖入窗口。"
                : localSearch ? "搜索本地音乐，或添加音频文件／文件夹。"
                : search ? "搜索曲目后，结果会显示在这里。" : props.filter ? "这个音源下暂无曲目，选择「全部」查看完整列表。" : "曲目列表为空。"}
            </li>
          )}
          {props.tracks.map((track, index) => (
            <li key={track.id}>
              <div className={"flex items-center gap-1 px-2 rounded-xl " + (props.activeId === track.id ? "neu-pressed" : "hover:bg-recessed/50")}
                onContextMenu={(event) => props.onTrackMenu(event, track)}>
                <button className="flex flex-1 min-w-0 items-center gap-2 text-left p-2" aria-haspopup="menu" onClick={() => props.onPlay(index)}>
                  <TrackCover track={track} />
                  <span className="min-w-0 flex-1">
                    <span className="block truncate text-sm font-semibold">
                      {props.activeId === track.id && <span className="fn-eq" aria-hidden="true"><i /><i /><i /><i /></span>}
                      {track.title}</span>
                    <span className="block truncate text-xs text-neutral-500">{track.artist}</span>
                  </span>
                  <span className="fn-source-chip" title={track.source}>{sources.find(item => item.value === track.source)?.label ?? track.source}</span>
                  {track.duration_ms > 0 && <span className="font-mono text-xs text-neutral-500">{formatMs(track.duration_ms)}</span>}
                </button>
                <button className="fn-icon" title="切换收藏" aria-label={"收藏 " + track.title}
                  aria-pressed={favorites.has(track.id)} onClick={() => props.onFavorite(track)}>
                  <Heart size={15} className={favorites.has(track.id) ? "text-coralSignal fill-current" : "text-neutral-500"} />
                </button>
                <button className="fn-icon" title="下一首播放" aria-label={"下一首播放 " + track.title} onClick={() => props.onQueueNext(track)}>
                  <ListPlus size={16} />
                </button>
                <button className="fn-icon" title="加入歌单" aria-label={"加入歌单 " + track.title} aria-expanded={addingTrack === track.id}
                  onClick={() => { setMoving(false); setAddingTrack(addingTrack === track.id ? null : track.id); }}><Plus size={16} /></button>
                {props.playlist && (
                  <button className="fn-icon" title="从歌单移除" aria-label={"从歌单移除 " + track.title}
                    onClick={() => props.onRemove(props.playlist!.id, track.id)}><Trash2 size={14} /></button>
                )}
              </div>
              {addingTrack === track.id && (
                <div className="flex flex-wrap items-center gap-2 py-2 pl-7">
                  {props.playlist && (
                    <label className="text-xs flex items-center gap-1">
                      <input type="checkbox" checked={moving} onChange={(event) => setMoving(event.target.checked)} />移动
                    </label>
                  )}
                  {props.playlists.length === 0 && <span className="text-xs text-neutral-500">请先在左栏创建歌单。</span>}
                  {props.playlists.map((list) => (
                    <button className="fn-button" key={list.id} disabled={list.id === props.playlist?.id || (!moving && list.tracks.some((item) => item.id === track.id))} onClick={() => {
                      if (moving) props.onMove(list.id, track); else props.onAdd(list.id, track);
                      setAddingTrack(null);
                    }}>{list.name}</button>
                  ))}
                </div>
              )}
            </li>
          ))}
        </ul>
      </section>
    </div>
  );
}

export interface BiliFolder { id: string; title: string; count: number }

interface PlaylistDialogProps {
  mode: "create" | "import";
  onClose: () => void;
  onCreate: (name: string) => void;
  onImport: (source: OnlineSource, input: string) => Promise<void>;
  onFolders: () => Promise<BiliFolder[]>;
}

export function PlaylistDialog({ mode, onClose, onCreate, onImport, onFolders }: PlaylistDialogProps) {
  const [source, setSource] = useState<OnlineSource>("BILI");
  const [input, setInput] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [folders, setFolders] = useState<BiliFolder[] | null>(null);

  async function submit(value: string) {
    if (!value.trim() || busy) return;
    if (mode === "create") { onCreate(value.trim()); return; }
    setBusy(true);
    setError("");
    try { await onImport(source, value); }
    catch (cause) { setError(String(cause)); }
    finally { setBusy(false); }
  }

  async function fetchFolders() {
    setBusy(true);
    setError("");
    try { setFolders(await onFolders()); }
    catch (cause) { setError(String(cause)); }
    finally { setBusy(false); }
  }

  return (
    <div className="absolute inset-0 z-30 bg-black/35 grid place-items-center p-5"
      onKeyDown={(event) => { if (event.key === "Escape" && !busy) onClose(); }}>
      <section role="dialog" aria-modal="true" aria-labelledby="playlist-dialog-title"
        className="neu-raised rounded-2xl w-full max-w-md p-5 space-y-4">
        <h2 id="playlist-dialog-title" className="text-sm font-bold">{mode === "create" ? "新建歌单" : "导入在线歌单"}</h2>
        <form className="space-y-3" onSubmit={(event) => { event.preventDefault(); void submit(input); }}>
          {mode === "import" && (
            <select className="fn-input w-full" value={source} aria-label="歌单音源" disabled={busy}
              onChange={(event) => { setSource(event.target.value as OnlineSource); setInput(""); setError(""); }}>
              <option value="BILI">B 站收藏夹</option>
              <option value="NCM">网易云音乐</option>
              <option value="QQ">QQ 音乐</option>
            </select>
          )}
          <input autoFocus className="fn-input w-full" aria-label={mode === "create" ? "歌单名称" : "歌单链接或 ID"}
            placeholder={mode === "create" ? "歌单名称" : "粘贴分享链接或数字 ID"} maxLength={mode === "create" ? 80 : 2048}
            value={input} onChange={(event) => setInput(event.target.value)} disabled={busy} />
          {mode === "import" && source === "BILI" && (
            <>
              <button type="button" className="fn-button" disabled={busy} onClick={() => void fetchFolders()}><Download size={14} />拉取我的收藏夹</button>
              {folders && (
                <ul className="max-h-40 overflow-y-auto space-y-1">
                  {folders.length === 0 && <li className="text-xs text-neutral-500">此账号暂无收藏夹。</li>}
                  {folders.map((folder) => (
                    <li key={folder.id}><button type="button" className="fn-button w-full justify-between" disabled={busy}
                      onClick={() => setInput(folder.id)}>{folder.title}<span>{folder.count} 条</span></button></li>
                  ))}
                </ul>
              )}
            </>
          )}
          {error && <p role="alert" className="text-sm text-coralSignal">{error}</p>}
          <div className="flex justify-end gap-2">
            <button type="button" className="fn-button" disabled={busy} onClick={onClose}>关闭</button>
            <button type="submit" className="fn-button bg-charcoal text-white" disabled={busy || !input.trim()}>
              {busy ? "读取中…" : mode === "create" ? "创建" : "导入"}
            </button>
          </div>
        </form>
      </section>
    </div>
  );
}
