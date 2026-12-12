import type { RidgelineHistory } from "../ridgelineHistory";
import { useState } from "react";
import { Maximize2, Pause, Play, Repeat, Repeat1, Shuffle, SkipBack, SkipForward, SlidersHorizontal, X } from "lucide-react";
import { Track, formatMs, type PlayMode } from "../types";
import { PlayerProgress, Appearance } from "./AppearanceSettings";
import { PlayerArtwork } from "./PlayerArtwork";
import { DotMatrixTime } from "./DotMatrixTime";
import type { OpenTrackMenu } from "../trackActions";

interface QueueProps {
  queue: Track[];
  currentIndex: number;
  onPlay: (index: number) => void;
  onRemove: (index: number) => void;
  onTrackMenu: OpenTrackMenu;
}

export function QueueView({ queue, currentIndex, onPlay, onRemove, onTrackMenu }: QueueProps) {
  if (!queue.length) return <p className="p-3 text-center text-xs text-neutral-500">播放一首歌，或将曲目加入队列。</p>;
  return (
    <ol className="space-y-1" aria-label="播放队列">
      {queue.map((track, index) => (
        <li key={track.id + "/" + index} className="flex items-center gap-1 hover:bg-raised/60 rounded-lg"
          onContextMenu={(event) => onTrackMenu(event, track, index)}>
          <button className="min-w-0 flex-1 text-left px-2 py-1.5 text-xs truncate"
            aria-current={currentIndex === index ? "true" : undefined} onClick={() => onPlay(index)} title={track.title} aria-haspopup="menu">
            <span className="font-mono mr-2 text-neutral-500">{index + 1}</span>
            <span className={currentIndex === index ? "font-bold" : ""}>{track.title}</span>
          </button>
          {currentIndex !== index && <button className="fn-icon" aria-label={"从队列移除 " + track.title}
            onClick={() => onRemove(index)}><X size={13} /></button>}
        </li>
      ))}
    </ol>
  );
}

interface CompactProps {
  history: React.RefObject<RidgelineHistory>;
  track: Track | null;
  isPlaying: boolean;
  position: number;
  duration: number;
  mode: PlayMode;
  appearance: Appearance;
  expanded: boolean;
  windowChanging: boolean;
  error: string;
  currentLyric?: string;
  nextLyric?: string;
  queue: React.ReactNode;
  onExpand: () => void;
  onRestore: () => void;
  onDesk: () => void;
  onPrevious: () => void;
  onToggle: () => void;
  onNext: () => void;
  onMode: () => void;
  onSeek: (ms: number) => void;
}

export function CompactPlayer(props: CompactProps) {
  const [showControls, setShowControls] = useState(true);
  const ModeIcon = props.mode === "SINGLE" ? Repeat1 : props.mode === "SHUFFLE" ? Shuffle : Repeat;
  const modeLabel = props.mode === "SINGLE" ? "单曲循环" : props.mode === "SHUFFLE" ? "随机播放" : "列表循环";
  const progress = props.duration ? props.position / props.duration : 0;
  const controlsLabel = showControls ? "隐藏播控" : "显示播控";
  return (
    <section className="fn-mini-player h-full flex flex-col gap-1.5 min-h-0">
      <header className="flex gap-2 items-center shrink-0">
        <div className="fn-artwork-small w-10 h-10 rounded-lg shrink-0">
          <PlayerArtwork track={props.track} cover={props.appearance.cover} progress={progress} />
        </div>
        <div className="min-w-0 flex-1">
          <h1 className="font-bold text-sm truncate">{props.track?.title ?? "等待播放"}</h1>
          {props.track && <p className="text-xs text-neutral-500 truncate">{props.track.artist}</p>}
        </div>
        <button type="button" className="fn-button" disabled={props.windowChanging} onClick={props.onDesk}>桌搭</button>
        <button className="fn-button" aria-expanded={props.expanded} onClick={props.onExpand}>队列</button>
        <button className="fn-icon" title={controlsLabel} aria-label={controlsLabel} aria-expanded={showControls}
          aria-controls="mini-player-controls" onClick={() => setShowControls((shown) => !shown)}><SlidersHorizontal size={15} /></button>
        <button className="fn-icon" title="返回主窗口" aria-label="返回主窗口" disabled={props.windowChanging}
          onClick={props.onRestore}><Maximize2 size={16} /></button>
      </header>
      {props.expanded ? (
        <div className="flex-1 min-h-0 overflow-y-auto neu-pressed rounded-xl p-1">{props.queue}</div>
      ) : (
        <div className="fn-mini-lyrics flex-1 min-h-0" aria-label="同步歌词">
          {props.currentLyric && <p className="fn-mini-lyric-current" title={props.currentLyric}>{props.currentLyric}</p>}
          {props.nextLyric && <p className="fn-mini-lyric-next" title={props.nextLyric}>{props.nextLyric}</p>}
          {!props.currentLyric && !props.nextLyric && props.track && (
            <p className="fn-mini-lyric-next">暂无同步歌词</p>
          )}
        </div>
      )}
      <div className="fn-mini-progress rounded-lg px-2 flex items-center gap-2 shrink-0">
        <DotMatrixTime value={formatMs(props.position)} />
        <div className="flex-1 relative min-w-0">
          <PlayerProgress history={props.history} durationMs={props.duration} appearance={props.appearance} seedKey={props.track?.id ?? "idle"}
            progress={progress} isPlaying={props.isPlaying}
            onSeek={(part) => props.onSeek(part * props.duration)} />
        </div>
        <DotMatrixTime value={formatMs(props.duration)} />
      </div>
      {showControls && (
        <div id="mini-player-controls" className="flex items-center justify-center gap-3 shrink-0">
          <button className="fn-icon" title={modeLabel} aria-label={modeLabel} onClick={props.onMode}><ModeIcon size={16} /></button>
          <button className="fn-icon" aria-label="上一首" onClick={props.onPrevious}><SkipBack size={17} /></button>
          <button className="fn-icon fn-play-control bg-limeSignal text-charcoal" aria-label={props.isPlaying ? "暂停" : "播放"}
            onClick={props.onToggle}>{props.isPlaying ? <Pause size={17} /> : <Play size={17} />}</button>
          <button className="fn-icon" aria-label="下一首" onClick={props.onNext}><SkipForward size={17} /></button>
          <button className="fn-button" aria-label="快进 15 秒" onClick={() => props.onSeek(props.position + 15000)}>+15s</button>
        </div>
      )}
      {props.error && <p role="alert" className="text-xs text-coralSignal truncate" title={props.error}>{props.error}</p>}
    </section>
  );
}
