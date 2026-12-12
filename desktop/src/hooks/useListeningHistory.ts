import { useCallback, useEffect, useState } from "react";
import { appendListeningHistory, legacyHistory, loadListeningHistory } from "../listeningHistory";
import { todayKey, type PlayHistoryItem, type Track } from "../types";

export function useListeningHistory() {
  const [history, setHistory] = useState(legacyHistory);
  const [historyReady, setHistoryReady] = useState(false);
  const [historyReadError, setHistoryReadError] = useState("");
  const [historyError, setHistoryError] = useState("");

  useEffect(() => {
    let active = true;
    loadListeningHistory().then((saved) => { if (active) setHistory(saved); })
      .catch(() => { if (active) setHistoryReadError("听歌记录读取失败，请重启后重试。"); })
      .finally(() => { if (active) setHistoryReady(true); });
    return () => { active = false; };
  }, []);

  const recordPlay = useCallback((track: Track) => {
    const now = new Date();
    const entry: PlayHistoryItem = {
      id: crypto.randomUUID(), track, played_at: now.getTime(), date_key: todayKey(now), hour: now.getHours(),
    };
    void appendListeningHistory(entry).catch(() => {
      setHistoryError("听歌记录写入失败，新增记录可在本次会话导出备份。");
    }).then(() => setHistory((prev) => [entry, ...prev]));
  }, []);

  function restoreHistory(entries: PlayHistoryItem[]) {
    setHistory(entries);
    setHistoryError("");
  }

  return { history, historyReady, historyReadError, historyError, recordPlay, restoreHistory };
}
