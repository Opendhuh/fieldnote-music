import React, { useMemo, useState } from "react";
import { PlayHistoryItem, DiaryEntry, Track, todayKey } from "../types";

interface Props {
  history: PlayHistoryItem[];
  diaries: DiaryEntry[];
  onPlayTrack: (track: Track) => void;
  onJumpToDiary: () => void;
}

export const CalendarView: React.FC<Props> = ({ history, diaries, onPlayTrack, onJumpToDiary }) => {
  const [selectedDay, setSelectedDay] = useState<string>(todayKey());

  const now = new Date();
  const year = now.getFullYear();
  const month = now.getMonth() + 1;
  const daysInMonth = new Date(year, month, 0).getDate();

  const dailyMap = useMemo(() => {
    const map: Record<string, PlayHistoryItem[]> = {};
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
          <button
            onClick={onJumpToDiary}
            className="bg-charcoal text-white text-xs font-medium px-4 py-2 rounded-full"
          >
            + 写日记
          </button>
        </div>

        <div className="flex-1 flex gap-6 my-5 min-h-0">
          {/* Left Stats */}
          <div className="w-44 flex flex-col justify-between shrink-0">
            <div>
              <p className="text-xs text-neutral-500">本月听歌</p>
              <p className="text-5xl font-extrabold font-mono tabular-nums mt-1">{monthItems.length}</p>
              <span className="inline-block mt-2 bg-limeSignal text-charcoal font-mono text-[11px] font-bold px-2.5 py-0.5 rounded-full">
                ● ACTIVE
              </span>
            </div>
            <div className="space-y-2.5 text-xs border-t border-neutral-300/60 pt-3">
              <div className="flex justify-between">
                <span className="text-neutral-500">当日播放</span>
                <span className="font-mono font-bold">{selectedItems.length} 首</span>
              </div>
              <div className="flex justify-between">
                <span className="text-neutral-500">本月日记</span>
                <span className="font-mono font-bold">
                  {diaries.filter((d) => d.date_key.startsWith(monthPrefix)).length} 篇
                </span>
              </div>
            </div>
          </div>

          {/* Right Vertical Dot-Matrix */}
          <div className="flex-1 neu-pressed dot-matrix rounded-2xl p-4 flex flex-col justify-end overflow-x-auto">
            <div className="flex items-end justify-between gap-1 h-48">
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
                    className="flex flex-col items-center justify-end gap-1 h-full flex-1 group"
                  >
                    <div className="flex flex-col-reverse items-center gap-1">
                      {dots === 0 ? (
                        <span className="w-2 h-2 rounded-full border border-neutral-400/50" />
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
          <button onClick={onJumpToDiary} className="bg-charcoal text-white px-3.5 py-1.5 rounded-full">
            读日记 →
          </button>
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
        <div className="border-t border-neutral-300/60 pt-3">
          <p className="text-xs font-bold mb-2">当日音乐日记摘要</p>
          {selectedDiaries.length === 0 ? (
            <p className="text-xs text-neutral-400">这天还没有写下随笔</p>
          ) : (
            <div className="neu-pressed rounded-xl p-3 text-xs space-y-1">
              {selectedDiaries[0].slice_lyric && (
                <p className="font-mono text-[11px] text-neutral-500">
                  “{selectedDiaries[0].slice_lyric}”
                </p>
              )}
              <p className="text-neutral-700 line-clamp-3">{selectedDiaries[0].content}</p>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
