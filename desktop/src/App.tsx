import { memo, useCallback, useEffect, useState } from "react";
import { todayKey, type DiaryEntry, type Track } from "./types";
import type { DesktopData } from "./desktopBackup";
import { readList, downloadText, storageKeys } from "./services/storage";
import { pushFrontendLog } from "./services/diagnostics";
import { useAccounts } from "./hooks/useAccounts";
import { useLibrary } from "./hooks/useLibrary";
import { useListeningHistory } from "./hooks/useListeningHistory";
import { usePlayer } from "./hooks/usePlayer";
import { useTrackMenu } from "./hooks/useTrackMenu";
import { useUpdater } from "./hooks/useUpdater";
import { useWindow } from "./hooks/useWindow";
import { useAppearanceImage } from "./useWallpaper";
import { AccountsView } from "./components/AccountsView";
import { AppearanceSettings, appearanceStyle, readAppearance } from "./components/AppearanceSettings";
import { BackupPanel } from "./components/BackupPanel";
import { CalendarView } from "./components/CalendarView";
import { DeskMode } from "./components/DeskMode";
import { DiaryView } from "./components/DiaryView";
import { LibraryView, PlaylistDialog } from "./components/LibraryView";
import { LyricsPanel } from "./components/LyricsPanel";
import { PlayerBar } from "./components/PlayerBar";
import { CompactPlayer, QueueView } from "./components/QueueView";
import { Sidebar, type Tab } from "./components/Sidebar";
import { SpectralMonitor, SpectralRidgeline } from "./components/SpectralMonitor";
import { SourcePicker, TrackMenu } from "./components/TrackActions";
import { WindowChrome } from "./components/WindowChrome";

const Library = memo(LibraryView);
const Calendar = memo(CalendarView);
const Queue = memo(QueueView);

export default function App() {
  const [tab, setTab] = useState<Tab>("LIBRARY");
  const [monitorOpen, setMonitorOpen] = useState(false);
  const [panel, setPanel] = useState<"lyrics" | "queue">("lyrics");
  const [appearance, setAppearance] = useState(readAppearance);
  const wallpaper = useAppearanceImage("wallpaper");
  const asciiImage = useAppearanceImage("ascii");
  const [diaries, setDiaries] = useState(() => readList<DiaryEntry>("diaries"));
  const [draftSlice, setDraftSlice] = useState<{ track?: Track; ms?: number; lyric?: string } | null>(null);
  const [diaryDate, setDiaryDate] = useState(todayKey);
  const [editingDiary, setEditingDiary] = useState<DiaryEntry | null>(null);

  const accounts = useAccounts();
  const updater = useUpdater();
  const showLibrary = useCallback(() => setTab("LIBRARY"), []);
  const library = useLibrary(showLibrary);
  const {
    collection, openCollection, playlists, playlistDialog, setPlaylistDialog, savePlaylist,
    tracks, favorites, toggleFav, addTrackToPlaylist,
  } = library;
  const { history, historyReady, historyReadError, historyError, recordPlay, restoreHistory } = useListeningHistory();
  const player = usePlayer(appearance.autoFallback, recordPlay);
  const {
    currentTrack, currentIndex, queue, removeQueued, queueNext, isPlaying, positionMs, durationMs, playbackProgress,
    lyrics, activeLyricIdx, ridgelineRef, playMode, cyclePlayMode, volume, playbackError,
    playFromList, playPrev, playNext, togglePlay, seekTo, switchTrackSource,
  } = player;
  const { windowView, mini, desk, deskImmersive, setDeskImmersive, windowChanging, changeWindow } = useWindow(player.setPlaybackError);
  const {
    trackMenu, openTrackMenu, closeTrackMenu, sourcePicker, setSourcePicker, closeSourcePicker,
    trackNotice, showNotice, copyTrack,
  } = useTrackMenu();

  useEffect(() => { localStorage.setItem(storageKeys.diaries, JSON.stringify(diaries)); }, [diaries]);
  useEffect(() => { localStorage.setItem(storageKeys.appearance, JSON.stringify(appearance)); }, [appearance]);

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

  const playLibraryTrack = useCallback((index: number) => {
    void playFromList(tracks, index);
  }, [playFromList, tracks]);

  const playSingleTrack = useCallback((track: Track, ms = 0) => playFromList([track], 0, ms), [playFromList]);

  const enqueue = useCallback((track: Track) => {
    queueNext(track);
    setPanel("queue");
  }, [queueNext]);

  const jumpToDiary = useCallback((date: string, entry?: DiaryEntry) => {
    setDraftSlice(null);
    setDiaryDate(date);
    setEditingDiary(entry ?? null);
    setTab("DIARY");
  }, []);

  function applyBackup(data: Partial<DesktopData>) {
    if (data.favorites) library.setFavorites(data.favorites);
    if (data.history) restoreHistory(data.history);
    if (data.diaries) {
      setDiaries(data.diaries);
      setEditingDiary(null);
      setDraftSlice(null);
    }
    if (data.playlists) library.restorePlaylists(data.playlists);
    if (data.appearance) setAppearance(data.appearance);
    if (data.playMode) player.setPlayMode(data.playMode);
    if (data.volume !== undefined) player.setVolume(data.volume);
    if (data.images) {
      wallpaper.restored(data.images.wallpaper);
      asciiImage.restored(data.images.ascii);
    }
    pushFrontendLog("INFO", "BACKUP", "桌面端备份已恢复");
  }

  const playQueued = useCallback((index: number) => {
    void playFromList(queue, index);
  }, [playFromList, queue]);

  const queueView = (
    <Queue queue={queue} currentIndex={currentIndex} onPlay={playQueued} onRemove={removeQueued}
      onTrackMenu={openTrackMenu} />
  );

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
      <audio ref={player.audioRef} {...player.audioProps} />

      {desk ? (
        <DeskMode track={currentTrack} imageUrl={asciiImage.url} settings={appearance.ascii} isPlaying={isPlaying}
          compact={mini} immersive={deskImmersive} windowChanging={windowChanging} error={playbackError} positionMs={positionMs} durationMs={durationMs}
          currentLyric={lyrics[activeLyricIdx]?.text} nextLyric={lyrics[activeLyricIdx + 1]?.text}
          onRestore={() => void changeWindow("main")} onPlayer={() => void changeWindow("mini-player")}
          onResize={() => void changeWindow(mini ? "full-desk" : "mini-desk")}
          onImmersive={setDeskImmersive}
          onPrevious={playPrev} onToggle={togglePlay} onNext={playNext} onSeek={seekTo} />
      ) : mini ? (
        <CompactPlayer history={ridgelineRef} track={currentTrack} isPlaying={isPlaying} position={positionMs} duration={durationMs}
          mode={playMode} appearance={appearance} expanded={panel === "queue"} windowChanging={windowChanging}
          currentLyric={lyrics[activeLyricIdx]?.text} nextLyric={lyrics[activeLyricIdx + 1]?.text}
          error={playbackError} queue={queueView} onExpand={() => setPanel((value) => value === "queue" ? "lyrics" : "queue")}
          onRestore={() => void changeWindow("main")} onDesk={() => void changeWindow("mini-desk")}
          onPrevious={playPrev} onToggle={togglePlay} onNext={playNext}
          onMode={cyclePlayMode} onSeek={seekTo} />
      ) : <>
        {/* 全屏山脊监听台或三栏控制台 */}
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
          <div className="fn-console flex-1 flex gap-4 min-h-0">
            <Sidebar tab={tab} setTab={setTab} authMap={accounts.authMap} errorCount={accounts.errorCount}
              collection={collection} playlists={playlists} favoriteCount={favorites.length} localCount={library.localTracks.length}
              openCollection={openCollection} setPlaylistDialog={setPlaylistDialog} />

            <main className="flex-1 flex flex-col gap-4 min-w-0 min-h-0">
              {tab === "LIBRARY" && (
                <Library key={collection} {...library.viewProps} activeId={currentTrack?.id}
                  onPlay={playLibraryTrack} onTrackMenu={openTrackMenu} onQueueNext={enqueue} />
              )}

              {tab === "APPEARANCE" && (
                <AppearanceSettings history={ridgelineRef} value={appearance} onChange={setAppearance} wallpaper={wallpaper} asciiImage={asciiImage} track={currentTrack} isPlaying={isPlaying}
                  playbackProgress={playbackProgress} lyrics={lyrics} activeLyricIndex={activeLyricIdx}
                  onSeek={seekTo} durationMs={durationMs} />
              )}

              {tab === "CALENDAR" && (
                <>
                  {(historyReadError || historyError) && <p role="status" className="shrink-0 text-xs text-coralSignal">{historyReadError || historyError}</p>}
                  <Calendar history={history} diaries={diaries} onPlayTrack={playSingleTrack}
                    onTrackMenu={openTrackMenu} onJumpToDiary={jumpToDiary} />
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
                  onPlaySlice={playSingleTrack}
                />
              )}

              {tab === "ACCOUNTS" && (
                <AccountsView accounts={accounts} updater={updater}>
                  <BackupPanel
                    current={{ favorites, history, diaries, playlists, appearance, playMode, volume,
                      images: { wallpaper: wallpaper.image, ascii: asciiImage.image } }}
                    ready={historyReady && !wallpaper.busy && !asciiImage.busy}
                    readError={historyReadError || (wallpaper.readFailed || asciiImage.readFailed ? "无法读取已保存的图片，请重启后重试。" : "")}
                    onRestore={applyBackup}
                    onDownload={downloadText}
                  />
                </AccountsView>
              )}
            </main>

            {/* 右侧监听台：仅在曲库页显示 */}
            {tab === "LIBRARY" && (
              <aside className="fn-monitor w-60 lg:w-64 xl:w-80 neu-raised rounded-3xl p-4 flex flex-col gap-3 shrink-0 min-h-0">
                <button
                  type="button"
                  onClick={() => setMonitorOpen(true)}
                  className="fn-ridgeline-preview relative rounded-2xl aspect-square w-full max-h-48 cursor-pointer shrink-0 disabled:cursor-default"
                  aria-label="打开五频段山脊监听台"
                  title="点击展开全屏山脊监听台"
                  disabled={!currentTrack}
                >
                  <span className="fn-readout"><span><i className="fn-led" />{isPlaying ? "LIVE" : currentTrack ? "PAUSED" : "READY"}</span>5-BAND FFT</span>
                  <SpectralRidgeline trackId={currentTrack?.id} isPlaying={isPlaying} progress={playbackProgress}
                    ridgelineRef={ridgelineRef} compact />
                </button>
                <div className="text-center">
                  <p className="text-sm font-bold truncate">{currentTrack?.title ?? "等待播放"}</p>
                  <p className="font-mono text-[11px] text-neutral-500 truncate mt-0.5">
                    {currentTrack ? `${currentTrack.artist} · ${currentTrack.quality_tag}` : "FIELDNOTE MONITOR"}
                  </p>
                </div>
                <div className="fn-panel-tabs flex gap-2 shrink-0">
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
        <PlayerBar player={player} appearance={appearance} monitorOpen={monitorOpen} windowChanging={windowChanging}
          onToggleMonitor={() => currentTrack && setMonitorOpen((open) => !open)}
          onShowQueue={() => { setTab("LIBRARY"); setMonitorOpen(false); setPanel("queue"); }}
          onMiniPlayer={() => void changeWindow("mini-player")} openTrackMenu={openTrackMenu} />
      </>}
      {playlistDialog && (
        <PlaylistDialog mode={playlistDialog} onClose={() => setPlaylistDialog(null)} onCreate={savePlaylist}
          onFolders={library.loadFolders} onImport={library.importPlaylist} />
      )}
      {trackMenu && <TrackMenu key={`${trackMenu.track.id}:${trackMenu.x}:${trackMenu.y}`}
        target={trackMenu} playlists={playlists} favorite={favorites.some((track) => track.id === trackMenu.track.id)}
        onClose={closeTrackMenu}
        onFavorite={() => { toggleFav(trackMenu.track); closeTrackMenu(); }}
        onAdd={(id) => { addTrackToPlaylist(id, trackMenu.track); closeTrackMenu(); showNotice("已添加到歌单"); }}
        onCopy={(field) => { void copyTrack(trackMenu.track, field); closeTrackMenu(); }}
        onChangeSource={() => { setSourcePicker(trackMenu); closeTrackMenu(false); }} />}
      {sourcePicker && <SourcePicker track={sourcePicker.track}
        onClose={closeSourcePicker}
        onApply={(candidate) => switchTrackSource(sourcePicker, candidate)} />}
      {trackNotice && <p className="fn-track-notice" role="status">{trackNotice}</p>}
    </div>
  );
}
