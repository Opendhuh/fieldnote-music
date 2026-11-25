import React, { useLayoutEffect, useMemo, useRef, useState } from "react";
import { ChevronLeft, ChevronRight, Play } from "lucide-react";
import { PlayHistoryItem, DiaryEntry, Track, formatMs, todayKey } from "../types";

interface Props {
  history: PlayHistoryItem[];
  diaries: DiaryEntry[];
  onPlayTrack: (track: Track, positionMs?: number) => void;
  onJumpToDiary: (date: string, entry?: DiaryEntry) => void;
}

function DiaryPreview({ entry, onClose, onEdit, onPlayTrack }: {
  entry: DiaryEntry;
  onClose: () => void;
  onEdit: () => void;
  onPlayTrack: Props["onPlayTrack"];
}) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  useLayoutEffect(() => {
    const dialog = dialogRef.current;
    if (dialog && !dialog.open) dialog.showModal();
  }, []);

  function close() {
    dialogRef.current?.close();
    onClose();
  }

  const track = entry.track;

  return (
    <dialog ref={dialogRef} aria-labelledby="calendar-diary-title"
      className="m-auto w-[calc(100%_-_2rem)] max-w-xl rounded-3xl bg-[rgb(var(--fn-raised,238_241_245))] p-0 text-inherit shadow-2xl backdrop:bg-black/40"
      onCancel={(event) => { event.preventDefault(); close(); }}
      onKeyDown={(event) => event.stopPropagation()}>
      <div className="flex max-h-[78vh] flex-col">
        <header className="flex flex-wrap items-center justify-between gap-2 px-6 pt-6 pb-4">
          <h2 id="calendar-diary-title" className="text-base font-bold">{entry.date_key} · 音乐日记</h2>
          {entry.mood && <span className="neu-pressed rounded-full px-3 py-1 text-xs">{entry.mood}</span>}
        </header>
        <div role="region" aria-label="日记正文" tabIndex={0} className="mx-3 min-h-0 space-y-3 overflow-y-auto rounded-lg px-3 py-1">
          <p className="whitespace-pre-wrap break-words text-sm leading-relaxed">{entry.content || "这篇日记没有正文。"}</p>
          {(track || entry.slice_lyric || entry.slice_ms != null) && (
            <div className="neu-pressed space-y-2 rounded-2xl p-3 text-xs">
              {track && <p className="break-words font-semibold">{track.title} · {track.artist}</p>}
              {entry.slice_lyric && <blockquote className="whitespace-pre-wrap break-words">{entry.slice_lyric}</blockquote>}
              <div className="flex flex-wrap items-center gap-2">
                {entry.slice_ms != null && <span className="font-mono tabular-nums">{formatMs(entry.slice_ms)}</span>}
                {track && (
                  <button type="button" className="fn-button" onClick={() => { close(); onPlayTrack(track, entry.slice_ms); }}>
                    <Play size={14} />{entry.slice_ms == null ? "播放关联歌曲" : "回听切片"}
                  </button>
                )}
              </div>
            </div>
          )}
        </div>
        <footer className="flex justify-end gap-2 px-6 pt-4 pb-6">
          <button type="button" className="fn-button" onClick={close}>关闭</button>
          <button type="button" className="fn-button bg-charcoal text-white" onClick={() => { close(); onEdit(); }}>编辑</button>
        </footer>
      </div>
    </dialog>
  );
}

export const CalendarView: React.FC<Props> = ({ history, diaries, onPlayTrack, onJumpToDiary }) => {
  const [selectedDay, setSelectedDay] = useState<string>(todayKey());
  const [previewId, setPreviewId] = useState<string | null>(null);

  const [monthDate, setMonthDate] = useState(() => new Date());
  const year = monthDate.getFullYear();
  const month = monthDate.getMonth() + 1;
  const daysInMonth = new Date(year, month, 0).getDate();

  const dailyMap = useMemo(() => {
    const map: Record<string, PlayHistoryItem[]> = Object.create(null);
    history.forEach((h) => {
      if (!map[h.date_key]) map[h.date_key] = [];
      map[h.date_key].push(h);
    });
    return map;
  }, [history]);

  const monthPrefix = `${year}-${String(month).padStart(2, "0")}-`;
  const monthItems = useMemo(
    () => history.filter((h) => h.date_key.startsWith(monthPrefix)),
    [history, monthPrefix]
  );

  const selectedItems = dailyMap[selectedDay] || [];
  const selectedDiaries = diaries.filter((d) => d.date_key === selectedDay);
  const preview = selectedDiaries.find((entry) => entry.id === previewId);
  const shiftMonth = (delta: number) => {
    const next = new Date(year, month - 1 + delta, 1);
    setMonthDate(next);
    setSelectedDay(todayKey(next));
  };

  return (
    <div className="flex-1 flex gap-4 min-h-0">
      {/* Main Vertical Dot-Matrix Card */}
      <div className="flex-[1.4] neu-raised rounded-3xl p-6 flex flex-col justify-between min-h-0">
        <div className="flex items-start justify-between">
          <div>
            <h2 className="text-xl font-extrabold">听歌日历 · LISTENING CALENDAR</h2>
            <p className="font-mono text-xs text-neutral-500 mt-0.5">
              {year}年{month}月 · 累计听歌 {history.length} 首
            </p>
          </div>
          <div className="flex items-center gap-1">
            <button className="fn-icon" aria-label="上个月" onClick={() => shiftMonth(-1)}><ChevronLeft size={16} /></button>
            <button className="fn-icon" aria-label="下个月" onClick={() => shiftMonth(1)}><ChevronRight size={16} /></button>
            <button className="fn-button bg-charcoal text-white" onClick={() => onJumpToDiary(selectedDay)}>写日记</button>
          </div>
        </div>

        <div className="flex-1 flex gap-6 my-5 min-h-0">
          {/* Left Stats */}
          <div className="w-24 xl:w-40 flex flex-col justify-between shrink-0">
            <div>
              <p className="text-xs text-neutral-500">当月播放</p>
              <p className="text-5xl font-extrabold font-mono tabular-nums mt-1">{monthItems.length}</p>
            </div>
            <div className="space-y-2.5 text-xs border-t border-neutral-300/60 pt-3">
              <div className="flex justify-between">
                <span className="text-neutral-500">当日播放</span>
                <span className="font-mono font-bold">{selectedItems.length} 首</span>
              </div>
              <div className="flex justify-between">
                <span className="text-neutral-500">当月日记</span>
                <span className="font-mono font-bold">
                  {diaries.filter((d) => d.date_key.startsWith(monthPrefix)).length} 篇
                </span>
              </div>
            </div>
          </div>

          {/* Right Vertical Dot-Matrix */}
          <div className="flex-1 neu-pressed dot-matrix rounded-2xl p-4 flex flex-col justify-end overflow-x-auto">
            <div className="flex items-end justify-between gap-1 h-48 min-w-[310px]">
              {Array.from({ length: daysInMonth }, (_, i) => {
                const day = i + 1;
                const key = `${monthPrefix}${String(day).padStart(2, "0")}`;
                const count = (dailyMap[key] || []).length;
                const hasDiary = diaries.some((d) => d.date_key === key);
                const dots = Math.min(14, count);
                const isSelected = selectedDay === key;
                return (
                  <button
                    key={key}
                    onClick={() => setSelectedDay(key)}
                    title={`${key}: ${count} 首`}
                    aria-pressed={isSelected}
                    className="flex flex-col items-center justify-end gap-1 h-full flex-1 group"
                  >
                    <div className="flex flex-col-reverse items-center gap-1">
                      {dots === 0 ? (
                        <span className={"w-2 h-2 rounded-full border " + (hasDiary ? "bg-coralSignal border-coralSignal" : "border-neutral-400/50")} />
                      ) : (
                        Array.from({ length: dots }, (_, dIdx) => (
                          <span
                            key={dIdx}
                            className={`w-2 h-2 rounded-full transition ${
                              dIdx === dots - 1 && hasDiary
                                ? "bg-coralSignal"
                                : isSelected
                                ? "bg-charcoal"
                                : "bg-charcoal/75 group-hover:bg-charcoal"
                            }`}
                          />
                        ))
                      )}
                    </div>
                    <span
                      className={`font-mono text-[9px] mt-1 ${
                        isSelected
                          ? "bg-limeSignal text-charcoal font-bold px-1 rounded"
                          : "text-neutral-400"
                      }`}
                    >
                      {day % 5 === 0 || day === 1 || isSelected ? String(day).padStart(2, "0") : ""}
                    </span>
                  </button>
                );
              })}
            </div>
          </div>
        </div>

        <div className="neu-pressed rounded-2xl px-4 py-3 flex items-center justify-between text-xs">
          <span className="text-neutral-600">
            已选中 <strong className="font-mono text-charcoal">{selectedDay}</strong> · 当日共计{" "}
            <strong>{selectedItems.length}</strong> 次播放记录
          </span>
        </div>
      </div>

      {/* Right Daily Record & Diary Summary */}
      <div className="w-80 neu-raised rounded-3xl p-5 flex flex-col gap-4 shrink-0 min-h-0">
        <div className="flex items-center justify-between">
          <h3 className="text-sm font-bold">{selectedDay} · 听歌记录</h3>
          <span className="font-mono text-xs text-neutral-500">{selectedItems.length} 首</span>
        </div>
        <div className="flex-1 overflow-y-auto space-y-2 pr-1">
          {selectedItems.length === 0 ? (
            <p className="text-xs text-neutral-400 text-center mt-8">当日暂无播放记录</p>
          ) : (
            selectedItems.map((item) => (
              <div
                key={item.id}
                onClick={() => onPlayTrack(item.track)}
                className="neu-pressed rounded-xl px-3 py-2 cursor-pointer hover:opacity-90"
              >
                <p className="text-xs font-semibold truncate">{item.track.title}</p>
                <p className="font-mono text-[10px] text-neutral-500 mt-0.5">
                  {new Date(item.played_at).toTimeString().slice(0, 5)} · {item.track.source}
                </p>
              </div>
            ))
          )}
        </div>
        <div className="border-t border-neutral-300/60 pt-3 max-h-44 overflow-y-auto">
          <p className="text-xs font-bold mb-2">当日音乐日记摘要</p>
          {selectedDiaries.length === 0 ? (
            <p className="text-xs text-neutral-400">这天还没有写下随笔</p>
          ) : (
            <ul className="space-y-2">
              {selectedDiaries.map((entry) => (
                <li key={entry.id}>
                  <button type="button" aria-haspopup="dialog" className="neu-pressed text-left w-full rounded-xl p-3 text-xs space-y-1"
                    onClick={() => setPreviewId(entry.id)}>
                    <p className="text-neutral-700 line-clamp-2">{entry.content}</p>
                    <span className="text-neutral-500">预览日记</span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
      {preview && <DiaryPreview entry={preview} onClose={() => setPreviewId(null)}
        onEdit={() => onJumpToDiary(preview.date_key, preview)} onPlayTrack={onPlayTrack} />}
    </div>
  );
};
