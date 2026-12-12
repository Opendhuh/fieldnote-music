import { memo, useEffect, useRef, useState, type CSSProperties } from "react";
import { BookOpen, Calendar, Download, FolderOpen, Heart, ListMusic, Music, Plus, Database, SlidersHorizontal, ChevronLeft, ChevronRight } from "lucide-react";
import { version as desktopVersion } from "../../src-tauri/tauri.conf.json";
import type { Playlist } from "../types";

export type Tab = "LIBRARY" | "CALENDAR" | "DIARY" | "ACCOUNTS" | "APPEARANCE";
const primaryNavigation = [
  { id: "LIBRARY", label: "曲库总览", icon: Music },
  { id: "CALENDAR", label: "听歌日历", icon: Calendar },
  { id: "DIARY", label: "音乐日记", icon: BookOpen },
  { id: "APPEARANCE", label: "外观与播放", icon: SlidersHorizontal },
  { id: "ACCOUNTS", label: "音源与日志", icon: Database },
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
  const [collapsed, setCollapsed] = useState(() => localStorage.getItem("fn_sidebar_collapsed") === "true");
  const [popup, setPopup] = useState(false);
  const sidebar = useRef<HTMLElement>(null);
  const toggle = useRef<HTMLButtonElement>(null);
  const lists = useRef<HTMLButtonElement>(null);
  const inLibrary = tab === "LIBRARY";
  const primary = !inLibrary || collection === "search";

  function changeWidth() {
    setPopup(false);
    setCollapsed(value => !value);
    toggle.current?.focus();
  }
  useEffect(() => {
    localStorage.setItem("fn_sidebar_collapsed", String(collapsed));
  }, [collapsed]);

  useEffect(() => {
    function keydown(event: KeyboardEvent) {
      if (event.key === "Escape" && popup) {
        setPopup(false);
        lists.current?.focus();
      }
      if (!event.defaultPrevented && event.ctrlKey && !event.altKey && !event.shiftKey && event.code === "KeyB" && !event.repeat
          && !document.querySelector('[role="dialog"], [role="menu"]')
          && !(event.target instanceof HTMLElement && event.target.closest('input, textarea, select, [contenteditable]'))) {
        event.preventDefault();
        changeWidth();
      }
    }
    function dismiss(event: Event) {
      if (event.target instanceof Node && !sidebar.current?.contains(event.target)) setPopup(false);
    }
    window.addEventListener("keydown", keydown);
    document.addEventListener("pointerdown", dismiss);
    document.addEventListener("focusin", dismiss);
    return () => {
      window.removeEventListener("keydown", keydown);
      document.removeEventListener("pointerdown", dismiss);
      document.removeEventListener("focusin", dismiss);
    };
  }, [popup]);

  function select(id: string) {
    if (popup) lists.current?.focus();
    setPopup(false);
    openCollection(id);
  }
  function navigate(id: Tab) {
    setPopup(false);
    if (id === "LIBRARY") openCollection("search");
    else setTab(id);
  }
  function dialog(mode: "create" | "import") {
    setPopup(false);
    setPlaylistDialog(mode);
  }

  const playlistButtons = (
      <div className="fn-playlists space-y-1">
        <div className="flex items-center gap-1">
          <p className="text-xs font-semibold text-neutral-500 mr-auto">歌单</p>
          <button type="button" className="fn-button px-1.5" aria-label="新建歌单" onClick={() => dialog("create")}>
            <Plus size={14} />新建
          </button>
          <button type="button" className="fn-button px-1.5" aria-label="导入在线歌单" onClick={() => dialog("import")}>
            <Download size={14} />导入
          </button>
        </div>
        <button className="fn-sidebar-row" aria-current={tab === "LIBRARY" && collection === "favorites" ? "page" : undefined}
          onClick={() => select("favorites")}>
          <Heart size={14} className="text-coralSignal" /><span className="flex-1 truncate">我喜欢的音乐</span><span>{favoriteCount}</span>
        </button>
        <button className="fn-sidebar-row" aria-current={tab === "LIBRARY" && collection === "local" ? "page" : undefined}
          onClick={() => select("local")}>
          <FolderOpen size={14} /><span className="flex-1 truncate">本地音乐</span><span>{localCount}</span>
        </button>
        {playlists.map((list) => (
          <button key={list.id} className="fn-sidebar-row" title={list.name} aria-current={tab === "LIBRARY" && collection === list.id ? "page" : undefined}
            onClick={() => select(list.id)}>
            <ListMusic size={14} /><span className="flex-1 truncate">{list.name}</span><span>{list.tracks.length}</span>
          </button>
        ))}
      </div>
  );
  return (
    <aside ref={sidebar} className="fn-sidebar" data-collapsed={collapsed}>
      <nav className="fn-rail" aria-label="快捷导航">
        <div className="fn-logo" aria-label="Fieldnote Music" role="img"><i /><i /><i /><i /><i /></div>
        {primaryNavigation.map(({ id, label, icon: Icon }) => (
          <button key={id} title={label} aria-label={label} aria-current={tab === id && primary ? "page" : undefined}
            onClick={() => navigate(id)}><Icon /></button>
        ))}
        <hr />
        <button title="我喜欢的音乐" aria-current={inLibrary && collection === "favorites" ? "page" : undefined}
          onClick={() => select("favorites")}><Heart className="text-coralSignal" /></button>
        <button title="本地音乐" aria-current={inLibrary && collection === "local" ? "page" : undefined}
          onClick={() => select("local")}><FolderOpen /></button>
        <button ref={lists} title="歌单" aria-expanded={collapsed ? popup : true}
          aria-current={inLibrary && playlists.some(list => list.id === collection) ? "page" : undefined}
          onClick={() => {
            if (collapsed) setPopup(!popup);
            else sidebar.current?.querySelector<HTMLButtonElement>(".fn-playlists button")?.focus();
          }}><ListMusic /></button>
        <button ref={toggle} className="fn-fold" title={collapsed ? "展开侧栏 (Ctrl+B)" : "收起侧栏 (Ctrl+B)"}
          aria-controls="fn-navigation" aria-expanded={!collapsed} aria-keyshortcuts="Control+b" onClick={changeWidth}>
          {collapsed ? <ChevronRight /> : <ChevronLeft />}
        </button>
      </nav>
      <div className="fn-drawer" id="fn-navigation" aria-hidden={collapsed}>
        <div className="fn-drawer-body neu-raised">
          <div>
            <h1 className="text-base font-extrabold tracking-tight">FIELDNOTE MUSIC</h1>
            <p className="font-mono text-[10px] text-neutral-500 mt-0.5">AUDIO CONSOLE v{desktopVersion}</p>
          </div>

          <div className="fn-source-status neu-pressed rounded-full px-3 py-2 flex items-center justify-between">
            <div className="flex items-center gap-2">
              {(["BILI", "NCM", "QQ"] as const).map((s) => (
                <span
                  key={s}
                  title={`${s}: ${authMap[s] ? "已连接" : "未登录"}`}
                  className={`w-2.5 h-2.5 rounded-full ${
                    authMap[s] ? "bg-limeSignal shadow-[0_0_6px_#D4F542]" : "bg-neutral-400"
                  }`}
                />
              ))}
            </div>
            <span className="font-mono text-[10px] text-neutral-500">SOURCE</span>
          </div>

          <nav className="fn-primary-nav" aria-label="主导航"
            style={{ "--fn-nav-index": primaryNavigation.findIndex((item) => item.id === tab) } as CSSProperties}>
            {primary && <span className="fn-nav-slider" aria-hidden="true" />}
            {primaryNavigation.map((item) => {
              const Icon = item.icon;
              return (
                <button
                  type="button"
                  key={item.id}
                  aria-current={tab === item.id && primary ? "page" : undefined}
                  onClick={() => navigate(item.id)}
                  className="fn-primary-nav-button flex w-full items-center justify-between px-3 text-sm font-medium"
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
          {!collapsed && playlistButtons}
        </div>
      </div>
      {popup && <div className="fn-list-popup neu-raised">{playlistButtons}</div>}
    </aside>
  );
});
