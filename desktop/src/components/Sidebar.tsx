import { memo, type CSSProperties } from "react";
import { BookOpen, Calendar, Download, FolderOpen, Heart, ListMusic, Music, Plus, Settings } from "lucide-react";
import { version as desktopVersion } from "../../src-tauri/tauri.conf.json";
import type { Playlist } from "../types";

export type Tab = "LIBRARY" | "CALENDAR" | "DIARY" | "ACCOUNTS" | "APPEARANCE";
const primaryNavigation = [
  { id: "LIBRARY", label: "曲库总览", icon: Music },
  { id: "CALENDAR", label: "听歌日历", icon: Calendar },
  { id: "DIARY", label: "音乐日记", icon: BookOpen },
  { id: "APPEARANCE", label: "外观与播放", icon: Settings },
  { id: "ACCOUNTS", label: "音源与日志", icon: Settings },
] as const;

interface Props {
  tab: Tab;
  setTab: (tab: Tab) => void;
  authMap: Record<string, boolean>;
  errorCount: number;
  collection: string;
  playlists: Playlist[];
  favoriteCount: number;
  localCount: number;
  openCollection: (id: string) => void;
  setPlaylistDialog: (mode: "create" | "import") => void;
}

export const Sidebar = memo(function Sidebar({
  tab, setTab, authMap, errorCount, collection, playlists, favoriteCount, localCount, openCollection, setPlaylistDialog,
}: Props) {
  return (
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
          style={{ "--fn-nav-index": primaryNavigation.findIndex((item) => item.id === tab) } as CSSProperties}>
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
            <Heart size={14} className="text-coralSignal" /><span className="flex-1 truncate">我喜欢的音乐</span><span>{favoriteCount}</span>
          </button>
          <button className="fn-sidebar-row" aria-current={tab === "LIBRARY" && collection === "local" ? "page" : undefined}
            onClick={() => openCollection("local")}>
            <FolderOpen size={14} /><span className="flex-1 truncate">本地音乐</span><span>{localCount}</span>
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
  );
});
