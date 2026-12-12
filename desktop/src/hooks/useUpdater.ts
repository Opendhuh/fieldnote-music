import { useState } from "react";
import { invoke } from "@tauri-apps/api/core";
import { pushFrontendLog } from "../services/diagnostics";

interface UpdateInfo {
  direct_download: boolean;
  latest_version: string;
  has_update: boolean;
  release_notes: string;
  download_url: string;
}

export function useUpdater() {
  const [checkingUpdate, setCheckingUpdate] = useState(false);
  const [updateInfo, setUpdateInfo] = useState<UpdateInfo | null>(null);
  const [updateError, setUpdateError] = useState("");

  const handleCheckUpdate = async () => {
    setCheckingUpdate(true);
    setUpdateInfo(null);
    setUpdateError("");
    try {
      const info = await invoke<UpdateInfo>("check_app_update");
      setUpdateInfo(info);
    } catch (err) {
      const msg = String(err);
      setUpdateError(msg);
      pushFrontendLog("ERROR", "UPDATE", `检查更新失败: ${msg}`);
    } finally {
      setCheckingUpdate(false);
    }
  };

  const handleOpenUpdateUrl = (url: string) => {
    invoke("open_external_url", { url }).catch((err) => {
      setUpdateError("无法打开浏览器，请手动访问 GitHub 发布页");
      pushFrontendLog("ERROR", "UPDATE", `打开下载链接失败: ${String(err)}`);
    });
  };

  return { checkingUpdate, updateInfo, updateError, handleCheckUpdate, handleOpenUpdateUrl };
}
