import { ListMusic, Maximize2, Minimize2, Pause, PictureInPicture2, Play, Repeat, Repeat1, Shuffle, SkipBack, SkipForward, Volume2 } from "lucide-react";
import { PlayerProgress, type Appearance } from "./AppearanceSettings";
import { formatMs } from "../types";
import type { Player } from "../hooks/usePlayer";
import type { OpenTrackMenu } from "../trackActions";

interface Props {
  player: Player;
  appearance: Appearance;
  monitorOpen: boolean;
  windowChanging: boolean;
  onToggleMonitor: () => void;
  onShowQueue: () => void;
  onMiniPlayer: () => void;
  openTrackMenu: OpenTrackMenu;
}

export function PlayerBar({ player, appearance, monitorOpen, windowChanging, onToggleMonitor, onShowQueue, onMiniPlayer, openTrackMenu }: Props) {
  const {
    currentTrack, currentIndex, playPrev, playNext, togglePlay, isPlaying, playMode, cyclePlayMode,
    seekTo, positionMs, durationMs, playbackProgress, volume, setVolume,
  } = player;

  return (
    <footer
      onClick={onToggleMonitor}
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
          onChange={(e) => setVolume(Number(e.target.value))}
          aria-label="音量"
          className="w-16 xl:w-24 accent-[var(--fn-accent)] cursor-pointer"
        />
        <button
          onClick={onShowQueue}
          title="播放队列" aria-label="播放队列"
          className="p-1.5 rounded-lg hover:bg-white/10"
        ><ListMusic className="w-4 h-4" /></button>
        <button
          disabled={windowChanging}
          onClick={onMiniPlayer}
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
          onClick={onToggleMonitor}
          title={monitorOpen ? "折叠监听台" : "展开全屏监听台"}
          className="p-1.5 rounded-lg hover:bg-white/10"
        >
          {monitorOpen ? <Minimize2 className="w-4 h-4 text-limeSignal" /> : <Maximize2 className="w-4 h-4 text-neutral-300" />}
        </button>
      </div>
    </footer>
  );
}
