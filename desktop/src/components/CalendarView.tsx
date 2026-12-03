import React, { useLayoutEffect, useMemo, useRef, useState } from "react";
import { ChevronLeft, ChevronRight, Play, Plus } from "lucide-react";
import { PlayHistoryItem, DiaryEntry, Track, formatMs, todayKey } from "../types";
import type { OpenTrackMenu } from "../trackActions";
import { decodeHtmlEntities } from "../decodeHtmlEntities";
import { AnnualListeningHeatmap, MonthlyListeningMatrices, calendarMonth } from "./ListeningHeatmap";

interface Props {
  history: PlayHistoryItem[];
  diaries: DiaryEntry[];
  onPlayTrack: (track: Track, positionMs?: number) => void;
  onTrackMenu: OpenTrackMenu;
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
              {track && <p className="break-words font-semibold">{decodeHtmlEntities(track.title)} · {decodeHtmlEntities(track.artist)}</p>}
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

const weekdays = ["一", "二", "三", "四", "五", "六", "日"];
const trackCount = (count: number) => `${String(count).padStart(2, "0")} TRK`;

export const CalendarView: React.FC<Props> = ({ history, diaries, onPlayTrack, onTrackMenu, onJumpToDiary }) => {
  const [selectedDay, setSelectedDay] = useState<string>(todayKey());
  const [previewId, setPreviewId] = useState<string | null>(null);
  const [showYear, setShowYear] = useState(false);
  const [year, month] = selectedDay.split("-").map(Number);
  const { leading, days } = useMemo(() => calendarMonth(year, month), [year, month]);

  const dailyMap = useMemo(() => {
    const map: Record<string, PlayHistoryItem[]> = Object.create(null);
    history.forEach((h) => {
      if (!map[h.date_key]) map[h.date_key] = [];
      map[h.date_key].push(h);
    });
    return map;
  }, [history]);

  const dayCounts = useMemo(() => new Map(Object.entries(dailyMap).map(([date, rows]) => [date, rows.length])), [dailyMap]);
  const diaryDates = useMemo(() => new Set(diaries.map((entry) => entry.date_key)), [diaries]);
  const years = useMemo(() => {
    const values = new Set([year, new Date().getFullYear()]);
    for (const key of [...dayCounts.keys(), ...diaryDates]) {
      const recordedYear = Number(key.slice(0, 4));
      if (recordedYear >= 1900 && recordedYear <= 9999) values.add(recordedYear);
    }
    return [...values].sort((a, b) => b - a);
  }, [year, dayCounts, diaryDates]);
  const monthTotal = days.reduce((sum, date) => sum + (dayCounts.get(date) ?? 0), 0);
  const activeDays = days.filter((date) => dayCounts.has(date)).length;

  const selectedItems = dailyMap[selectedDay] || [];
  const selectedDiaries = diaries.filter((d) => d.date_key === selectedDay);
  const preview = selectedDiaries.find((entry) => entry.id === previewId);
  const chooseDate = (date: string) => {
    setSelectedDay(date);
    setShowYear(false);
  };
  const shiftMonth = (delta: number) => {
    const date = new Date(year, month - 1 + delta, 1);
    if (date.getFullYear() >= 1900 && date.getFullYear() <= 9999) chooseDate(todayKey(date));
  };

  return (
    <div className="flex-1 flex gap-4 min-h-0">
      <div className="flex-1 min-w-0 neu-raised rounded-3xl p-4 flex flex-col gap-3 min-h-0">
        <header className="flex flex-wrap items-center gap-1.5 shrink-0">
          <h2 className="mr-auto text-sm font-bold">听歌日历</h2>
          <input type="date" className="fn-input fn-calendar-date" aria-label="跳转到日期" min="1900-01-01" max="9999-12-31"
            value={selectedDay} onChange={(event) => { if (event.currentTarget.value && event.currentTarget.validity.valid) chooseDate(event.currentTarget.value); }} />
          <button type="button" className="fn-button" onClick={() => chooseDate(todayKey())}>今天</button>
          <button type="button" className="fn-button" aria-expanded={showYear} aria-controls="listening-year-months"
            onClick={() => setShowYear((value) => !value)}>全年</button>
          <button type="button" className="fn-button bg-charcoal text-white" onClick={() => onJumpToDiary(selectedDay)}>写日记</button>
        </header>
        <div className="fn-calendar-month-bar">
          <button type="button" className="fn-icon" aria-label="上个月" onClick={() => shiftMonth(-1)}><ChevronLeft size={16} /></button>
          <span className="text-sm font-bold whitespace-nowrap">{year} 年 {month} 月</span>
          <button type="button" className="fn-icon" aria-label="下个月" onClick={() => shiftMonth(1)}><ChevronRight size={16} /></button>
          <span className="fn-calendar-status" aria-label={`本月 ${monthTotal} 次播放，${activeDays} 天有记录`}>
            MONTH: <strong>{monthTotal} TRK</strong> <span aria-hidden="true">·</span> ACTIVE: <strong>{activeDays} DAYS</strong>
          </span>
        </div>
        <div className="fn-calendar-grid flex-1 overflow-y-auto min-h-0">
          {showYear && (
            <div id="listening-year-months" className="fn-calendar-overview">
              <div className="flex items-center gap-1.5">
                <button type="button" className="fn-icon" aria-label="上一年" disabled={year <= 1900}
                  onClick={() => setSelectedDay(todayKey(new Date(year - 1, month - 1, 1)))}><ChevronLeft size={16} /></button>
                <select className="fn-input" aria-label="选择年份" value={year}
                  onChange={(event) => setSelectedDay(todayKey(new Date(Number(event.currentTarget.value), month - 1, 1)))}>
                  {years.map((value) => <option key={value} value={value}>{value} 年</option>)}
                </select>
                <button type="button" className="fn-icon" aria-label="下一年" disabled={year >= 9999}
                  onClick={() => setSelectedDay(todayKey(new Date(year + 1, month - 1, 1)))}><ChevronRight size={16} /></button>
              </div>
              <MonthlyListeningMatrices year={year} counts={dayCounts} onSelect={chooseDate} />
            </div>
          )}
          <div className="grid grid-cols-7 gap-1" aria-label={`${month} 月的日期`}>
            {weekdays.map((day) => <span key={day} className="py-1 text-center text-xs text-neutral-500">{day}</span>)}
            {Array.from({ length: leading }, (_, index) => <span key={index} aria-hidden="true" />)}
            {days.map((date, index) => {
              const count = dayCounts.get(date) ?? 0;
              const hasDiary = diaryDates.has(date);
              return <button key={date} type="button" className="fn-calendar-cell" data-activity={count > 0}
                aria-pressed={selectedDay === date} aria-label={`${date}，${count} 次播放${hasDiary ? "，有日记" : ""}`}
                onClick={() => chooseDate(date)}>
                <strong>{index + 1}{hasDiary && <span className="ml-1 text-coralSignal" aria-hidden="true">·</span>}</strong>
                {count > 0 && <span className="fn-calendar-tracks">{trackCount(count)}</span>}
              </button>;
            })}
          </div>
        </div>
        <AnnualListeningHeatmap year={year} selectedDay={selectedDay} counts={dayCounts} onSelect={chooseDate} />
      </div>

      {/* Right Daily Record & Diary Summary */}
      <div className="w-[40%] max-w-80 neu-raised rounded-3xl p-4 flex flex-col gap-3 shrink-0 min-h-0">
        <div className="flex items-center justify-between">
          <h3 className="text-sm font-bold">{selectedDay} · 听歌记录</h3>
          <span className="font-mono text-xs text-neutral-500">{selectedItems.length} 次</span>
        </div>
        <div className="flex-1 overflow-y-auto space-y-2 pr-1">
          {selectedItems.length === 0 ? (
            <p className="text-xs text-neutral-400 text-center mt-8">当日暂无播放记录</p>
          ) : (
            selectedItems.map((item) => {
              const title = decodeHtmlEntities(item.track.title);
              return (
                <button type="button" aria-haspopup="menu"
                  key={item.id}
                  onClick={() => onPlayTrack(item.track)}
                  onContextMenu={(event) => onTrackMenu(event, { ...item.track, title })}
                  title={title}
                  className="neu-pressed block w-full rounded-xl px-3 py-2 text-left hover:opacity-90"
                >
                  <p className="text-xs font-semibold truncate">{title}</p>
                  <p className="font-mono text-[10px] text-neutral-500 mt-0.5">
                    {new Date(item.played_at).toTimeString().slice(0, 5)} · {item.track.source}
                  </p>
                </button>
              );
            })
          )}
        </div>
        <div className="fn-calendar-diary-card neu-pressed">
          <h4 className="text-xs font-bold">当日音乐日记摘要</h4>
          {selectedDiaries.length === 0 ? (
            <button className="fn-button fn-calendar-diary-add" type="button" onClick={() => onJumpToDiary(selectedDay)}>
              <Plus size={13} aria-hidden="true" />写随笔
            </button>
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
