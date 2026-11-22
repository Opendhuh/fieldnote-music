import React, { useState } from "react";
import { Play, BookmarkPlus, Pencil, Trash2 } from "lucide-react";
import { DiaryEntry, Track, formatMs, todayKey } from "../types";

interface Props {
  diaries: DiaryEntry[];
  currentTrack: Track | null;
  currentPositionMs: number;
  currentLyric: string;
  draftSlice: { track?: Track; ms?: number; lyric?: string } | null;
  composeDate: string;
  editing: DiaryEntry | null;
  onClearDraftSlice: () => void;
  onSaveDiary: (entry: DiaryEntry) => void;
  onEditDiary: (entry: DiaryEntry | null) => void;
  onDeleteDiary: (id: string) => void;
  onPlaySlice: (track: Track, ms?: number) => void;
}

const MOODS = ["平静 · 放松", "深夜 · 治愈", "燃 · 现场感", "思绪万千"];

export const DiaryView: React.FC<Props> = ({
  diaries,
  currentTrack,
  currentPositionMs,
  currentLyric,
  draftSlice,
  composeDate,
  editing,
  onClearDraftSlice,
  onSaveDiary,
  onEditDiary,
  onDeleteDiary,
  onPlaySlice,
}) => {
  const [content, setContent] = useState("");
  const [mood, setMood] = useState(MOODS[0]);
  const [attachedSlice, setAttachedSlice] = useState<{
    track?: Track;
    ms?: number;
    lyric?: string;
  } | null>(draftSlice);

  React.useEffect(() => {
    if (draftSlice) setAttachedSlice(draftSlice);
  }, [draftSlice]);

  React.useEffect(() => {
    setContent(editing?.content ?? "");
    setMood(editing?.mood ?? MOODS[0]);
    if (editing) {
      setAttachedSlice({ track: editing.track, ms: editing.slice_ms, lyric: editing.slice_lyric });
    } else if (!draftSlice) {
      setAttachedSlice(null);
    }
  }, [editing, composeDate]);

  const handleSave = () => {
    if (!content.trim() && !attachedSlice?.lyric) return;
    onSaveDiary({
      id: editing?.id ?? crypto.randomUUID(),
      created_at: editing?.created_at ?? Date.now(),
      date_key: composeDate || todayKey(),
      mood,
      content: content.trim() || "记录了一段旋律切片。",
      track: attachedSlice?.track ?? (editing ? undefined : currentTrack ?? undefined),
      slice_ms: attachedSlice?.ms,
      slice_lyric: attachedSlice?.lyric,
    });
    setContent("");
    setAttachedSlice(null);
    onClearDraftSlice();
  };

  return (
    <div className="flex-1 flex gap-4 min-h-0">
      {/* Left Diary Stream */}
      <div className="flex-[1.35] flex flex-col gap-3 min-h-0">
        <div className="flex items-center justify-between">
          <div>
            <h2 className="text-xl font-extrabold">音乐日记 · MUSIC DIARY</h2>
            <p className="font-mono text-xs text-neutral-500">
              记录当下的旋律与心绪 · 累计 {diaries.length} 篇
            </p>
          </div>
        </div>
        <div className="flex-1 overflow-y-auto space-y-3 pr-1">
          {diaries.length === 0 ? (
            <div className="h-full neu-raised rounded-3xl flex items-center justify-center text-sm text-neutral-400">
              在右侧写下第一篇音乐日记，或从播放器一键切片歌词吧
            </div>
          ) : (
            diaries.map((d) => (
              <div key={d.id} className="neu-raised rounded-3xl p-5 space-y-3">
                <div className="flex items-center justify-between">
                  <span className="font-mono text-xs text-neutral-500">
                    {d.date_key} · {new Date(d.created_at).toTimeString().slice(0, 5)}
                  </span>
                  <div className="flex items-center gap-2">
                    <span className="neu-pressed px-2.5 py-0.5 rounded-full text-[11px]">
                      ● {d.mood}
                    </span>
                    <button
                      onClick={() => onEditDiary(d)}
                      aria-label="编辑日记"
                      className="fn-icon"
                    ><Pencil className="w-3.5 h-3.5" /></button>
                    <button
                      onClick={() => onDeleteDiary(d.id)}
                      aria-label="删除日记"
                      className="text-neutral-400 hover:text-coralSignal p-1"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </div>
                <p className="text-sm leading-relaxed text-neutral-800 whitespace-pre-wrap">
                  {d.content}
                </p>
                {d.track && (
                  <div className="neu-pressed rounded-2xl p-3 flex items-center justify-between gap-3">
                    <div className="flex items-center gap-3 min-w-0">
                      {d.track.cover_url && (
                        <img
                          src={d.track.cover_url}
                          referrerPolicy="no-referrer"
                          alt=""
                          className="w-10 h-10 rounded-xl object-cover shrink-0"
                        />
                      )}
                      <div className="min-w-0">
                        <p className="text-xs font-bold truncate">
                          {d.track.title} · {d.track.source}
                        </p>
                        {d.slice_lyric && (
                          <p className="font-mono text-[11px] text-neutral-500 truncate mt-0.5">
                            切片 {d.slice_ms != null ? formatMs(d.slice_ms) : ""}: “{d.slice_lyric}”
                          </p>
                        )}
                      </div>
                    </div>
                    <button
                      onClick={() => onPlaySlice(d.track!, d.slice_ms)}
                      className="w-8 h-8 rounded-full bg-limeSignal text-charcoal flex items-center justify-center shrink-0"
                    >
                      <Play className="w-4 h-4 ml-0.5" />
                    </button>
                  </div>
                )}
              </div>
            ))
          )}
        </div>
      </div>

      {/* Right Quick Slice Composer */}
      <div className="w-80 neu-raised rounded-3xl p-5 flex flex-col gap-3 shrink-0">
        <div className="flex items-center justify-between gap-2">
          <h3 className="text-sm font-bold">{editing ? "编辑日记" : "写日记"} · {composeDate}</h3>
          {editing && <button className="fn-button" onClick={() => onEditDiary(null)}>取消</button>}
        </div>
        <div className="flex flex-wrap gap-1.5">
          {MOODS.map((m) => (
            <button
              key={m}
              onClick={() => setMood(m)}
              className={`px-2.5 py-1 rounded-full text-[11px] transition ${
                mood === m ? "bg-charcoal text-white" : "neu-pressed text-neutral-600"
              }`}
            >
              {m}
            </button>
          ))}
        </div>

        <textarea
          value={content}
          onChange={(e) => setContent(e.target.value)}
          placeholder="写下此刻听歌的感受..."
          className="flex-1 neu-pressed rounded-2xl p-3.5 text-sm bg-transparent outline-none resize-none"
        />

        {attachedSlice?.lyric && (
          <div className="neu-pressed rounded-xl p-2.5 text-xs space-y-1">
            <p className="font-mono text-[10px] text-neutral-500">
              已挂载切片 {attachedSlice.ms != null ? formatMs(attachedSlice.ms) : ""}
            </p>
            <p className="font-medium text-charcoal">“{attachedSlice.lyric}”</p>
          </div>
        )}

        <button
          onClick={() => {
            if (!currentTrack) return;
            setAttachedSlice({
              track: currentTrack,
              ms: currentPositionMs,
              lyric: currentLyric || `标记了 ${formatMs(currentPositionMs)} 的旋律`,
            });
          }}
          className="neu-raised-sm py-2 rounded-xl text-xs font-semibold flex items-center justify-center gap-1.5"
        >
          <BookmarkPlus className="w-3.5 h-3.5" />
          提取当前歌词切片
        </button>

        <button
          onClick={handleSave}
          className="bg-charcoal text-limeSignal py-2.5 rounded-xl text-xs font-bold hover:opacity-90"
        >
          {editing ? "保存修改" : "保存到音乐日记"}
        </button>
      </div>
    </div>
  );
};
