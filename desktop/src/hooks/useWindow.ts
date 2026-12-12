import { useRef, useState } from "react";
import { invoke } from "@tauri-apps/api/core";

type WindowView = "main" | "mini-player" | "mini-desk" | "full-desk";

export function useWindow(onError: (message: string) => void) {
  const [windowView, setWindowView] = useState<WindowView>("main");
  const [deskImmersive, setDeskImmersive] = useState(false);
  const [windowChanging, setWindowChanging] = useState(false);
  const windowChangingRef = useRef(false);
  const mini = windowView === "mini-player" || windowView === "mini-desk";
  const desk = windowView === "mini-desk" || windowView === "full-desk";

  async function changeWindow(view: WindowView) {
    if (view === windowView || windowChangingRef.current) return;
    const nextMini = view === "mini-player" || view === "mini-desk";
    if (nextMini !== mini) {
      windowChangingRef.current = true;
      setWindowChanging(true);
      try {
        await invoke("set_mini_player", { enabled: nextMini });
      } catch (error) {
        onError("窗口切换失败：" + String(error));
        return;
      } finally {
        windowChangingRef.current = false;
        setWindowChanging(false);
      }
    }
    setDeskImmersive(false);
    setWindowView(view);
  }

  return { windowView, mini, desk, deskImmersive, setDeskImmersive, windowChanging, changeWindow };
}
