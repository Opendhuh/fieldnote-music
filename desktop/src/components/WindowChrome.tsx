import { getCurrentWindow } from "@tauri-apps/api/window";
import { Minus, Square, X } from "lucide-react";

export function WindowChrome({ onError }: { onError: (message: string) => void }) {
  async function control(action: "minimize" | "toggleMaximize" | "close") {
    try {
      await getCurrentWindow()[action]();
    } catch (error) {
      onError(`窗口操作失败：${String(error)}`);
    }
  }

  return (
    <div className="fn-window-chrome" role="group" aria-label="窗口控制">
      <div className="fn-window-drag" data-tauri-drag-region aria-hidden="true" />
      <button type="button" aria-label="最小化窗口" title="最小化" onClick={() => void control("minimize")}><Minus size={13} /></button>
      <button type="button" aria-label="最大化或还原窗口" title="最大化 / 还原" onClick={() => void control("toggleMaximize")}><Square size={10} /></button>
      <button type="button" aria-label="关闭窗口" title="关闭到托盘" onClick={() => void control("close")}><X size={13} /></button>
    </div>
  );
}
