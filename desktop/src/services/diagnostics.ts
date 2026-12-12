import { invoke } from "@tauri-apps/api/core";

export const pushFrontendLog = (level: "INFO" | "WARN" | "ERROR", tag: string, message: string) => {
  invoke("append_frontend_log", { level, tag, message }).catch(() => {});
};
