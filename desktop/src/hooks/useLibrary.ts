import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { invoke } from "@tauri-apps/api/core";
import { getCurrentWebview } from "@tauri-apps/api/webview";
import type { BiliFolder, SourceFilter } from "../components/LibraryView";
import type { ImportedPlaylist, OnlineSource, Playlist, Track } from "../types";
import { pushFrontendLog } from "../services/diagnostics";
import { readList, storageKeys } from "../services/storage";

interface ScanResult { tracks: Track[]; added: number; skipped: number }

export function useLibrary(showLibrary: () => void) {
  const [query, setQuery] = useState("");
  const [sourceFilter, setSourceFilter] = useState<SourceFilter>(null);
  const [searchResults, setSearchResults] = useState<Track[]>([]);
  const [searching, setSearching] = useState(false);
  const searchRequest = useRef(0);
  const [collection, setCollection] = useState("search");
  const [playlists, setPlaylists] = useState(() => readList<Playlist>("playlists"));
  const [playlistDialog, setPlaylistDialog] = useState<"create" | "import" | null>(null);
  const [localTracks, setLocalTracks] = useState<Track[]>([]);
  const [libraryNotice, setLibraryNotice] = useState("");
  const [scanning, setScanning] = useState(false);
  const scanningRef = useRef(false);
  const [favorites, setFavorites] = useState(() => readList<Track>("favorites"));

  useEffect(() => { localStorage.setItem(storageKeys.favorites, JSON.stringify(favorites)); }, [favorites]);
  useEffect(() => { localStorage.setItem(storageKeys.playlists, JSON.stringify(playlists)); }, [playlists]);

  const playlist = useMemo(() => playlists.find((item) => item.id === collection), [playlists, collection]);
  const [listFilter, setListFilter] = useState<SourceFilter>(null);
  const items = collection === "search" ? searchResults : collection === "local" ? localTracks
    : collection === "favorites" ? favorites : playlist?.tracks ?? [];

  const tracks = useMemo(() => collection !== "search" && listFilter
    ? items.filter(track => track.source === listFilter) : items, [items, listFilter, collection]);

  const handleSearch = useCallback(async (filter = sourceFilter) => {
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
  }, [query, sourceFilter, localTracks]);

  const onFilter = useCallback((filter: SourceFilter) => {
    if (collection !== "search") return setListFilter(filter);
    setSourceFilter(filter);
    void handleSearch(filter);
  }, [handleSearch, collection]);

  const openCollection = useCallback((id: string) => {
    setListFilter(null);
    if (id !== collection) {
      searchRequest.current++;
      setSearching(false);
    }
    setCollection(id);
    setLibraryNotice("");
    showLibrary();
  }, [collection, showLibrary]);

  const importLocal = useCallback(async (paths: string[]) => {
    if (!paths.length || scanningRef.current) return;
    scanningRef.current = true;
    setScanning(true);
    searchRequest.current++;
    setSearching(false);
    setListFilter(null);
    setCollection("local");
    showLibrary();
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
  }, [showLibrary]);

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
  }, [importLocal]);

  const pickLocal = useCallback(async (folders: boolean) => {
    try {
      const paths = await invoke<string[]>("pick_local_paths", { folders });
      await importLocal(paths);
    } catch (error) {
      setLibraryNotice(String(error));
    }
  }, [importLocal]);

  function savePlaylist(name: string, entries: Track[] = []) {
    const id = crypto.randomUUID();
    const tracks = Array.from(new Map(entries.map((track) => [track.id, track])).values());
    setPlaylists((lists) => [...lists, { id, name, tracks }]);
    setPlaylistDialog(null);
    openCollection(id);
  }

  async function importPlaylist(source: OnlineSource, input: string) {
    const imported = await invoke<ImportedPlaylist>("import_online_playlist", { source, input });
    if (!imported.tracks.length) throw new Error("歌单里没有可导入的曲目");
    savePlaylist(imported.name, imported.tracks);
  }

  function restorePlaylists(lists: Playlist[]) {
    setPlaylists(lists);
    if (!["search", "favorites", "local"].includes(collection)) setCollection("search");
  }

  const toggleFav = useCallback((track: Track) => {
    setFavorites((items) => items.some((item) => item.id === track.id)
      ? items.filter((item) => item.id !== track.id) : [track, ...items]);
  }, []);

  const playlistActions = useMemo(() => ({
    onAdd(id: string, track: Track) {
      setPlaylists((lists) => lists.map((list) => list.id === id && !list.tracks.some((item) => item.id === track.id)
        ? { ...list, tracks: [...list.tracks, track] } : list));
    },
    onMove(id: string, track: Track) {
      setPlaylists((lists) => lists.map((list) => {
        if (list.id === collection) return { ...list, tracks: list.tracks.filter((item) => item.id !== track.id) };
        if (list.id === id && !list.tracks.some((item) => item.id === track.id)) return { ...list, tracks: [...list.tracks, track] };
        return list;
      }));
    },
    onRemove(id: string, trackId: string) {
      setPlaylists((lists) => lists.map((list) =>
        id === list.id ? { ...list, tracks: list.tracks.filter((track) => track.id !== trackId) } : list));
    },
    onRename(name: string) {
      setPlaylists((lists) => lists.map((list) => list.id === collection ? { ...list, name } : list));
    },
    onDelete() {
      setPlaylists((lists) => lists.filter((list) => list.id !== collection));
      openCollection("favorites");
    },
  }), [collection, openCollection]);

  return {
    collection, openCollection, localTracks, favorites, setFavorites, playlists, restorePlaylists,
    tracks, toggleFav, addTrackToPlaylist: playlistActions.onAdd, playlistDialog, setPlaylistDialog,
    savePlaylist, importPlaylist, loadFolders: () => invoke<BiliFolder[]>("bili_favorite_folders"),
    viewProps: {
      collection, playlist, playlists, tracks, favorites, query, filter: collection === "search" ? sourceFilter : listFilter, searching,
      scanning, notice: libraryNotice, onQuery: setQuery, onFilter, onSearch: handleSearch,
      onScan: pickLocal, onFavorite: toggleFav, ...playlistActions,
    },
  };
}
