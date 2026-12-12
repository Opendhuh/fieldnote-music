import { useEffect, useMemo, useState } from "react";
import { invoke } from "@tauri-apps/api/core";
import { listen } from "@tauri-apps/api/event";
import type { LogEntry } from "../types";
import { pushFrontendLog } from "../services/diagnostics";

export function useAccounts() {
  const [authMap, setAuthMap] = useState<Record<string, boolean>>({});
  const [cookieInput, setCookieInput] = useState<Record<string, string>>({});
  const [showManualCookie, setShowManualCookie] = useState(false);
  const [logs, setLogs] = useState<LogEntry[]>([]);
  const [copiedTip, setCopiedTip] = useState(false);
  const [logLevel, setLogLevel] = useState("ALL");

  useEffect(() => {
    invoke<LogEntry[]>("get_logs").then(setLogs).catch(() => {});
    invoke<Record<string, boolean>>("get_auth_status").then(setAuthMap).catch(() => {});
    const unlistenPromise = listen<LogEntry>("fieldnote-log", (event) => {
      setLogs((prev) => [...prev.slice(-499), event.payload]);
    });
    return () => { unlistenPromise.then((fn) => fn()).catch(() => {}); };
  }, []);

  const errorCount = useMemo(() => logs.filter((l) => l.level === "ERROR").length, [logs]);
  const visibleLogs = useMemo(() => logs.filter((log) => logLevel === "ALL" || log.level === logLevel), [logs, logLevel]);

  const openNativeLogin = async (source: string) => {
    try {
      await invoke("open_login_window", { source });
    } catch (err) {
      pushFrontendLog("ERROR", "AUTH", `拉起 ${source} 登录窗口失败: ${String(err)}`);
    }
  };

  const captureNativeLogin = async (source: string) => {
    try {
      const ok = await invoke<boolean>("capture_login_cookies", { source });
      if (ok) {
        const updated = await invoke<Record<string, boolean>>("get_auth_status");
        setAuthMap(updated);
      }
    } catch (err) {
      pushFrontendLog("ERROR", "AUTH", `捕获 ${source} 凭证失败: ${String(err)}`);
    }
  };

  const saveSourceCookie = async (source: string) => {
    const val = cookieInput[source] || "";
    await invoke("save_cookie", { source, cookie: val });
    const updated = await invoke<Record<string, boolean>>("get_auth_status");
    setAuthMap(updated);
  };

  const logText = useMemo(() => visibleLogs.map((log) =>
    `[${log.time}] [${log.level}] [${log.tag}] ${log.message}`).join("\n"), [visibleLogs]);
  const copyLogs = async () => {
    try {
      await navigator.clipboard.writeText(logText);
      setCopiedTip(true);
      setTimeout(() => setCopiedTip(false), 1800);
    } catch (error) {
      pushFrontendLog("ERROR", "DIAGNOSTICS", "复制日志失败：" + String(error));
    }
  };

  async function clearLogs() {
    try {
      await invoke("clear_logs");
      setLogs([]);
    } catch (error) {
      pushFrontendLog("ERROR", "DIAGNOSTICS", "清空日志失败：" + String(error));
    }
  }

  return {
    authMap, cookieInput, setCookieInput, showManualCookie, setShowManualCookie,
    openNativeLogin, captureNativeLogin, saveSourceCookie, errorCount, logLevel, setLogLevel,
    visibleLogs, logCount: logs.length, logText, copyLogs, copiedTip, clearLogs,
  };
}
