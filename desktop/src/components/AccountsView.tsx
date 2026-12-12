import type { ReactNode } from "react";
import { CheckCircle2, Copy, Download, ExternalLink, RefreshCw, Terminal, Trash2 } from "lucide-react";
import { version as desktopVersion } from "../../src-tauri/tauri.conf.json";
import type { useAccounts } from "../hooks/useAccounts";
import type { useUpdater } from "../hooks/useUpdater";
import { downloadText } from "../services/storage";
import { todayKey } from "../types";

interface Props {
  accounts: ReturnType<typeof useAccounts>;
  updater: ReturnType<typeof useUpdater>;
  children: ReactNode;
}

export function AccountsView({ accounts, updater, children }: Props) {
  const {
    authMap, cookieInput, setCookieInput, showManualCookie, setShowManualCookie,
    openNativeLogin, captureNativeLogin, saveSourceCookie, errorCount, logLevel, setLogLevel,
    visibleLogs, logCount, logText, copyLogs, copiedTip, clearLogs,
  } = accounts;
  const { checkingUpdate, updateError, updateInfo, handleCheckUpdate, handleOpenUpdateUrl } = updater;

  return (
    <div className="flex-1 flex flex-col gap-4 min-h-0 overflow-y-auto pr-2">
      <div className="neu-raised rounded-3xl p-5 space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="text-sm font-bold">音源账号授权（原生登录窗口 · 自动捕获凭证）</h2>
          <button
            onClick={() => setShowManualCookie((v) => !v)}
            className="font-mono text-[11px] text-neutral-500 underline"
          >
            {showManualCookie ? "收起手动 Cookie" : "手动粘贴 Cookie"}
          </button>
        </div>
        <div className="grid grid-cols-3 gap-3">
          {(
            [
              { id: "BILI", name: "哔哩哔哩音频", hint: "SESSDATA · 192K DASH" },
              { id: "NCM", name: "网易云音乐", hint: "MUSIC_U · 320K/FLAC" },
              { id: "QQ", name: "QQ 音乐", hint: "qm_keyst · 桌面认证" },
            ] as const
          ).map((src) => (
            <div key={src.id} className="neu-pressed rounded-2xl p-3.5 space-y-2.5">
              <div className="flex items-center justify-between">
                <span className="text-xs font-bold">{src.name}</span>
                <span
                  className={`text-[10px] font-mono ${
                    authMap[src.id] ? "text-emerald-700 font-bold" : "text-coralSignal"
                  }`}
                >
                  {authMap[src.id] ? "● ONLINE" : "● OFFLINE"}
                </span>
              </div>
              <p className="font-mono text-[10px] text-neutral-500">{src.hint}</p>
              <div className="flex gap-2">
                <button
                  onClick={() => openNativeLogin(src.id)}
                  className="flex-1 bg-charcoal text-white text-xs py-1.5 rounded-xl flex items-center justify-center gap-1 hover:opacity-90"
                >
                  <ExternalLink className="w-3 h-3" />
                  拉起登录
                </button>
                <button
                  onClick={() => captureNativeLogin(src.id)}
                  className="flex-1 neu-raised-sm text-charcoal text-xs font-semibold py-1.5 rounded-xl flex items-center justify-center gap-1"
                >
                  <CheckCircle2 className="w-3 h-3 text-emerald-600" />
                  捕获凭证
                </button>
              </div>
              {showManualCookie && (
                <div className="flex gap-1.5 pt-1">
                  <input
                    value={cookieInput[src.id] || ""}
                    onChange={(e) => setCookieInput({ ...cookieInput, [src.id]: e.target.value })}
                    placeholder="手动粘贴 Cookie..."
                    className="flex-1 bg-raised rounded-lg px-2 py-1 text-[11px] outline-none"
                  />
                  <button
                    onClick={() => saveSourceCookie(src.id)}
                    className="bg-charcoal text-white text-[11px] px-2.5 rounded-lg"
                  >
                    存
                  </button>
                </div>
              )}
            </div>
          ))}
        </div>
      </div>

      {children}

      {/* 应用版本与更新检查 */}
      <div className="neu-raised rounded-3xl px-5 py-3.5 space-y-2.5">
        <div className="flex items-center justify-between gap-4">
          <div>
            <p className="text-xs font-bold">应用版本与更新 · APP UPDATE</p>
            <p className="font-mono text-[11px] text-neutral-500 mt-0.5">
              当前版本 v{desktopVersion}
              {updateError && <span className="text-coralSignal"> · {updateError}</span>}
              {!updateError && updateInfo && (
                updateInfo.has_update ? (
                  <span className="text-emerald-700 font-bold">
                    {" "}· 发现新版本 {updateInfo.latest_version}
                  </span>
                ) : (
                  <span> · 暂无更新 · 最新正式版 {updateInfo.latest_version}</span>
                )
              )}
            </p>
          </div>
          <div className="flex items-center gap-2">
            {updateError && (
              <button type="button" className="fn-button shrink-0"
                onClick={() => handleOpenUpdateUrl("https://github.com/Opendhuh/fieldnote-music/releases")}
                title="请选择以 D 结尾的桌面正式版">
                查看发布页
              </button>
            )}
            {!updateError && updateInfo?.has_update && (
              <button
                onClick={() => handleOpenUpdateUrl(updateInfo.download_url)}
                className="bg-limeSignal text-charcoal text-xs font-bold px-3.5 py-1.5 rounded-xl flex items-center gap-1.5 hover:opacity-90"
              >
                <ExternalLink className="w-3.5 h-3.5" />
                {updateInfo.direct_download ? "下载" : "查看发布页"} {updateInfo.latest_version}
              </button>
            )}
            <button
              onClick={handleCheckUpdate}
              disabled={checkingUpdate}
              className="bg-charcoal text-white text-xs px-3.5 py-1.5 rounded-xl flex items-center gap-1.5 hover:opacity-90 disabled:opacity-50"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${checkingUpdate ? "animate-spin" : ""}`} />
              {checkingUpdate ? "检查中..." : "检查更新"}
            </button>
          </div>
        </div>
        {!updateError && updateInfo?.has_update && updateInfo.release_notes && (
          <div className="neu-pressed rounded-xl p-3 font-mono text-[11px] text-neutral-600 max-h-24 overflow-y-auto whitespace-pre-wrap">
            {updateInfo.release_notes}
          </div>
        )}
      </div>
      {/* 实时运行日志与报错终端 */}
      <div className="flex-1 neu-raised rounded-3xl p-5 flex flex-col min-h-52 shrink-0">
        <div className="flex flex-wrap gap-2 items-center justify-between mb-3">
          <div className="flex items-center gap-2">
            <Terminal className="w-4 h-4 text-charcoal" />
            <h2 className="text-sm font-bold">诊断日志</h2>
            <span className="font-mono text-[11px] text-neutral-500">
              ({logCount} 条 / {errorCount} 报错)
            </span>
          </div>
          <div className="flex items-center gap-2">
            <select className="fn-input py-1" aria-label="日志级别" value={logLevel} onChange={(event) => setLogLevel(event.target.value)}>
              <option value="ALL">全部级别</option>
              <option value="INFO">信息</option>
              <option value="WARN">警告</option>
              <option value="ERROR">错误</option>
            </select>
            <button
              onClick={() => void copyLogs()}
              disabled={!visibleLogs.length}
              className="bg-charcoal text-white text-xs px-3 py-1.5 rounded-xl flex items-center gap-1.5"
            >
              <Copy className="w-3.5 h-3.5" />
              {copiedTip ? "已复制" : "复制"}
            </button>
            <button className="fn-button" disabled={!visibleLogs.length}
              onClick={() => downloadText("fieldnote-diagnostics-" + todayKey() + ".txt", logText, "text/plain;charset=utf-8")}>
              <Download size={14} />导出
            </button>
            <button
              onClick={() => void clearLogs()}
              className="neu-raised-sm text-xs px-3 py-1.5 rounded-xl flex items-center gap-1 text-neutral-600"
            >
              <Trash2 className="w-3.5 h-3.5" />
              清空
            </button>
          </div>
        </div>
        <div className="flex-1 neu-pressed rounded-2xl p-3.5 overflow-y-auto font-mono text-xs space-y-1.5 select-text">
          {visibleLogs.map((l, i) => (
            <div key={i} className="leading-relaxed break-all">
              <span className="text-neutral-400">[{l.time}]</span>{" "}
              <span
                className={
                  l.level === "ERROR"
                    ? "text-coralSignal font-bold"
                    : l.level === "WARN"
                    ? "text-amber-600 font-semibold"
                    : "text-emerald-700"
                }
              >
                [{l.level}]
              </span>{" "}
              <span className="text-neutral-600">[{l.tag}]</span>{" "}
              <span className="text-neutral-800">{l.message}</span>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
