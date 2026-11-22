import { useLayoutEffect, useRef } from "react";
import type { LyricLine } from "../types";
import { useReducedMotion } from "./useReducedMotion";

interface Props {
  lyrics: LyricLine[];
  activeIndex: number;
  isPlaying: boolean;
  onSeek: (ms: number) => void;
  onSlice?: (text: string, ms: number) => void;
}

export function LyricsPanel({ lyrics, activeIndex, isPlaying, onSeek, onSlice }: Props) {
  const scrollRef = useRef<HTMLDivElement>(null);
  const lineRef = useRef<HTMLDivElement>(null);
  const lastLine = useRef<HTMLDivElement | null>(null);
  const reducedMotion = useReducedMotion();

  useLayoutEffect(() => {
    const list = scrollRef.current;
    const line = lineRef.current;
    if (!list) return;
    const changed = lastLine.current !== line;
    lastLine.current = line;
    if (!line) {
      list.scrollTop = 0;
    } else if (!isPlaying && !changed) {
      list.scrollTo({ top: list.scrollTop, behavior: "instant" });
    } else {
      const top = line.offsetTop - (list.clientHeight - line.offsetHeight) / 2;
      list.scrollTo({ top: Math.max(0, top), behavior: isPlaying && !reducedMotion ? "smooth" : "instant" });
    }
  }, [activeIndex, lyrics, isPlaying, reducedMotion]);

  return (
    <section className="fn-lyrics neu-pressed flex-1 rounded-2xl min-h-0" aria-label="同步歌词">
      <div ref={scrollRef} className="fn-lyric-scroll">
        {lyrics.length === 0 && <p className="fn-lyric-empty text-neutral-500">暂无同步歌词</p>}
        {lyrics.map((line, index) => {
          const active = index === activeIndex;
          return (
            <div className="fn-lyric-line group" data-active={active} aria-current={active ? "true" : undefined}
              key={line.time_ms + "-" + index} ref={active ? lineRef : undefined}>
              <button type="button" className="fn-lyric-seek" onClick={() => onSeek(line.time_ms)}>{line.text}</button>
              {onSlice && (
                <button type="button" className="fn-lyric-slice" onClick={() => onSlice(line.text, line.time_ms)}>切片记入日记</button>
              )}
            </div>
          );
        })}
      </div>
    </section>
  );
}
