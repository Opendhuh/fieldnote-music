import { useEffect, useRef, useState } from "react";
import { Download, Upload } from "lucide-react";
import { encodeBackup, readBackup, restoreBackup, type BackupPreview, type DesktopData } from "../desktopBackup";
import { todayKey } from "../types";

interface Props {
  current: DesktopData;
  ready: boolean;
  readError: string;
  onRestore: (data: Partial<DesktopData>) => void;
  onDownload: (filename: string, text: string, type: string) => void;
}

const modes = { LIST: "列表循环", SINGLE: "单曲循环", SHUFFLE: "随机播放" };

function summary(data: Partial<DesktopData>) {
  return [
    data.favorites && `收藏 ${data.favorites.length} 首`,
    data.playlists && `歌单 ${data.playlists.length} 个`,
    data.history && `听歌记录 ${data.history.length} 条`,
    data.diaries && `日记 ${data.diaries.length} 篇`,
  ].filter(Boolean).join(" · ");
}

export function BackupPanel({ current, ready, readError, onRestore, onDownload }: Props) {
  const input = useRef<HTMLInputElement>(null);
  const dialog = useRef<HTMLDialogElement>(null);
  const [preview, setPreview] = useState<BackupPreview | null>(null);
  const [busy, setBusy] = useState("");
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");
  const disabled = Boolean(busy || !ready || readError);

  useEffect(() => {
    if (preview && !dialog.current?.open) dialog.current?.showModal();
  }, [preview]);

  async function run(label: string, action: () => Promise<void>) {
    if (disabled) return;
    setBusy(label);
    setError("");
    setMessage("");
    try {
      await action();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "备份操作失败，请重试。");
    } finally {
      setBusy("");
    }
  }

  function exportData() {
    void run("正在生成备份…", async () => {
      const json = await encodeBackup(current);
      onDownload(`fieldnote-backup-${todayKey()}.json`, json, "application/json");
      setMessage("已生成 JSON 备份");
    });
  }

  function restore() {
    if (!preview) return;
    void run("正在恢复…", async () => {
      await restoreBackup(preview.data, current.images);
      onRestore(preview.data);
      setPreview(null);
      setMessage("备份已恢复");
    });
  }

  const data = preview?.data;
  return (
    <section aria-label="本地数据备份" className="neu-raised rounded-3xl px-5 py-3.5 flex flex-wrap items-center justify-between gap-3">
      <div>
        <h2 className="text-xs font-bold">桌面端数据备份 · LOCAL VAULT</h2>
        <p className="text-[11px] text-neutral-500 mt-1">{summary(current)}</p>
        <p className="text-[11px] text-neutral-500 mt-1">含外观、壁纸、ASCII 图片和播放偏好。登录凭证和本地音频文件除外。</p>
        {!preview && <p role="status" className={`text-xs mt-1 empty:hidden ${readError || error ? "text-coralSignal" : ""}`}>
          {readError || error || busy || message}
        </p>}
      </div>
      <div className="flex gap-2">
        <input ref={input} type="file" accept=".json,application/json" className="hidden"
          onChange={(event) => {
            const file = event.target.files?.[0];
            event.target.value = "";
            if (file) void run("正在校验备份…", async () => setPreview(await readBackup(file)));
          }} />
        <button type="button" className="fn-button bg-charcoal text-white" disabled={disabled} onClick={exportData}>
          <Download size={14} />导出数据备份 (JSON)
        </button>
        <button type="button" className="fn-button neu-raised-sm" disabled={disabled} onClick={() => input.current?.click()}>
          <Upload size={14} />导入备份
        </button>
      </div>
      {preview && data && (
        <dialog ref={dialog} aria-labelledby="restore-title"
          className="m-auto w-[calc(100%_-_2rem)] max-w-md rounded-3xl bg-[rgb(var(--fn-raised,238_241_245))] text-inherit p-6 shadow-2xl backdrop:bg-black/40"
          onCancel={(event) => { event.preventDefault(); if (!busy) setPreview(null); }}
          onKeyDown={(event) => event.stopPropagation()}>
          <h2 id="restore-title" className="text-base font-bold">恢复备份预览</h2>
          <p className="text-xs mt-1 text-neutral-500">
            {preview.legacy ? "Windows 旧版备份 · v1" : "Windows 备份 · v2"}
            {preview.exportedAt && ` · ${preview.exportedAt}`}
          </p>
          <div className="neu-pressed rounded-xl p-4 my-4 text-xs leading-6">
            <p>{summary(data)}</p>
            {data.appearance && <p>外观及 ASCII 参数 · 自动换源{data.appearance.autoFallback ? "开启" : "关闭"}</p>}
            {data.playMode && data.volume !== undefined && <p>{modes[data.playMode]} · 音量 {Math.round(data.volume * 100)}%</p>}
            {data.images && <p>壁纸{data.images.wallpaper ? "将替换" : "将清空"} · ASCII 图片{data.images.ascii ? "将替换" : "将清空"}</p>}
          </div>
          <p className="text-xs leading-5">确认后将覆盖以上项目，包括数量为 0 的项目。备份中未列出的内容会保留。</p>
          <p role="status" className="mt-2 text-xs text-coralSignal empty:hidden">{error || busy}</p>
          <div className="flex justify-end gap-3 mt-5">
            <button type="button" className="fn-button" disabled={Boolean(busy)} onClick={() => setPreview(null)}>取消</button>
            <button type="button" className="fn-button bg-charcoal text-white" disabled={disabled} onClick={restore}>确认恢复</button>
          </div>
        </dialog>
      )}
    </section>
  );
}
