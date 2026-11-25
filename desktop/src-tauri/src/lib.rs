use axum::{
    body::Body,
    extract::{Path as AxumPath, State as AxumState},
    http::{header, HeaderMap, StatusCode},
    response::Response,
    routing::get,
    Router,
};
use chrono::Local;
use regex::Regex;
use reqwest::Client;
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::{
    collections::HashMap,
    fs,
    path::PathBuf,
    sync::{Arc, Mutex},
};
use tauri::{
    menu::{Menu, MenuItem},
    tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent},
    AppHandle, Emitter, LogicalSize, Manager, PhysicalPosition, PhysicalSize, State, WebviewWindow, WindowEvent,
};

mod local_library;
mod online_library;

const UA: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36";

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LogEntry {
    pub time: String,
    pub level: String, // INFO | WARN | ERROR
    pub tag: String,
    pub message: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Track {
    pub id: String,
    pub source: String,
    pub source_id: String,
    pub title: String,
    pub artist: String,
    pub cover_url: String,
    pub duration_ms: u64,
    pub quality_tag: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ResolvedStream {
    pub proxy_url: String,
    pub bitrate_tag: String,
    pub actual_source: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LyricLine {
    pub time_ms: u64,
    pub text: String,
}

#[derive(Debug, Clone)]
enum ProxyTarget {
    Remote {
        url: String,
        referer: String,
        cookie: Option<String>,
    },
    Local(PathBuf),
}

#[derive(Clone)]
struct ProxyState {
    client: Client,
    targets: Arc<Mutex<HashMap<String, ProxyTarget>>>,
}

struct AppState {
    client: Client,
    proxy_port: u16,
    targets: Arc<Mutex<HashMap<String, ProxyTarget>>>,
    cookies: Arc<Mutex<HashMap<String, String>>>,
    logs: Arc<Mutex<Vec<LogEntry>>>,
    data_dir: PathBuf,
    local_library_lock: Mutex<()>,
    main_window_layout: Mutex<Option<MainWindowLayout>>,
}

struct MainWindowLayout {
    position: PhysicalPosition<i32>,
    size: PhysicalSize<u32>,
    maximized: bool,
}

impl AppState {
    fn log(&self, app: &AppHandle, level: &str, tag: &str, msg: impl Into<String>) {
        let entry = LogEntry {
            time: Local::now().format("%H:%M:%S%.3f").to_string(),
            level: level.to_string(),
            tag: tag.to_string(),
            message: msg.into(),
        };
        if let Ok(mut guard) = self.logs.lock() {
            guard.push(entry.clone());
            if guard.len() > 500 {
                let overflow = guard.len() - 500;
                guard.drain(0..overflow);
            }
        }
        let _ = app.emit("fieldnote-log", &entry);
    }

    fn cookie_for(&self, source: &str) -> Option<String> {
        self.cookies
            .lock()
            .ok()
            .and_then(|m| m.get(source).cloned())
            .filter(|s| !s.trim().is_empty())
    }

    fn save_cookies_disk(&self) {
        if let Ok(map) = self.cookies.lock() {
            let _ = fs::create_dir_all(&self.data_dir);
            let path = self.data_dir.join("cookies.json");
            if let Ok(text) = serde_json::to_string_pretty(&*map) {
                let _ = fs::write(path, text);
            }
        }
    }
}

async fn proxy_stream_handler(
    AxumPath(id): AxumPath<String>,
    AxumState(state): AxumState<ProxyState>,
    req_headers: HeaderMap,
) -> Response {
    let target = {
        let guard = state.targets.lock().unwrap();
        guard.get(&id).cloned()
    };

    let (url, referer, cookie) = match target {
        Some(ProxyTarget::Local(path)) => return local_library::stream_file(&path, &req_headers).await,
        Some(ProxyTarget::Remote { url, referer, cookie }) => (url, referer, cookie),
        None => return Response::builder()
            .status(StatusCode::NOT_FOUND)
            .body(Body::from("Stream not found"))
            .unwrap(),
    };

    let mut builder = state
        .client
        .get(url)
        .header("User-Agent", UA)
        .header("Referer", referer);

    if let Some(c) = cookie {
        builder = builder.header("Cookie", c);
    }
    if let Some(range) = req_headers.get(header::RANGE) {
        if let Ok(r) = range.to_str() {
            builder = builder.header("Range", r);
        }
    }

    match builder.send().await {
        Ok(upstream) => {
            let status = StatusCode::from_u16(upstream.status().as_u16())
                .unwrap_or(StatusCode::OK);
            let mut resp = Response::builder()
                .status(status)
                .header(header::ACCESS_CONTROL_ALLOW_ORIGIN, "*");

            for h in [
                header::CONTENT_TYPE,
                header::CONTENT_LENGTH,
                header::CONTENT_RANGE,
                header::ACCEPT_RANGES,
            ] {
                if let Some(val) = upstream.headers().get(&h) {
                    resp = resp.header(h, val.clone());
                }
            }

            let stream = upstream.bytes_stream();
            resp.body(Body::from_stream(stream)).unwrap()
        }
        Err(e) => Response::builder()
            .status(StatusCode::BAD_GATEWAY)
            .body(Body::from(format!("Upstream error: {}", e)))
            .unwrap(),
    }
}

#[tauri::command]
fn get_logs(state: State<AppState>) -> Vec<LogEntry> {
    state.logs.lock().map(|g| g.clone()).unwrap_or_default()
}

#[tauri::command]
fn clear_logs(state: State<AppState>) {
    if let Ok(mut g) = state.logs.lock() {
        g.clear();
    }
}

#[tauri::command]
fn append_frontend_log(app: AppHandle, state: State<AppState>, level: String, tag: String, message: String) {
    state.log(&app, &level, &tag, message);
}

#[tauri::command]
fn get_auth_status(state: State<AppState>) -> HashMap<String, bool> {
    let mut res = HashMap::new();
    res.insert("BILI".to_string(), state.cookie_for("BILI").map(|c| c.contains("SESSDATA=")).unwrap_or(false));
    res.insert("NCM".to_string(), state.cookie_for("NCM").map(|c| c.contains("MUSIC_U=")).unwrap_or(false));
    res.insert("QQ".to_string(), state.cookie_for("QQ").map(|c| c.contains("qm_keyst=")).unwrap_or(false));
    res
}

#[tauri::command]
fn save_cookie(app: AppHandle, state: State<AppState>, source: String, cookie: String) {
    if let Ok(mut map) = state.cookies.lock() {
        if cookie.trim().is_empty() {
            map.remove(&source);
        } else {
            map.insert(source.clone(), cookie.trim().to_string());
        }
    }
    state.save_cookies_disk();
    state.log(&app, "INFO", "AUTH", format!("已更新 {} Cookie 凭证", source));
}

async fn search_bili(client: &Client, cookie: Option<String>, keyword: &str) -> Result<Vec<Track>, String> {
    let encoded = urlencoding::encode(keyword);
    let url = format!("https://api.bilibili.com/x/web-interface/search/type?search_type=video&keyword={}&page=1", encoded);
    let mut req = client.get(&url).header("User-Agent", UA).header("Referer", "https://www.bilibili.com/");
    if let Some(c) = cookie {
        req = req.header("Cookie", c);
    }
    let text = req.send().await.map_err(|e| e.to_string())?.text().await.map_err(|e| e.to_string())?;
    let v: Value = serde_json::from_str(&text).map_err(|e| e.to_string())?;
    let list = v["data"]["result"].as_array().cloned().unwrap_or_default();
    let tag_re = Regex::new(r"<[^>]+>").unwrap();

    let mut out = Vec::new();
    for item in list.into_iter().take(15) {
        let Some(bvid) = item["bvid"].as_str() else { continue };
        let raw_title = item["title"].as_str().unwrap_or("未知视频");
        let title = tag_re.replace_all(raw_title, "").to_string();
        let artist = item["author"].as_str().unwrap_or("UP主").to_string();
        let mut cover = item["pic"].as_str().unwrap_or("").to_string();
        if cover.starts_with("//") {
            cover = format!("https:{}", cover);
        } else if cover.starts_with("http://") {
            cover = cover.replacen("http://", "https://", 1);
        }
        let dur_str = item["duration"].as_str().unwrap_or("0:00");
        let parts: Vec<u64> = dur_str.split(':').filter_map(|p| p.parse().ok()).collect();
        let duration_ms = match parts.as_slice() {
            [m, s] => (m * 60 + s) * 1000,
            [h, m, s] => (h * 3600 + m * 60 + s) * 1000,
            _ => 0,
        };
        out.push(Track {
            id: format!("BILI:{}", bvid),
            source: "BILI".to_string(),
            source_id: bvid.to_string(),
            title,
            artist,
            cover_url: cover,
            duration_ms,
            quality_tag: "192K DASH".to_string(),
        });
    }
    Ok(out)
}

async fn search_ncm(client: &Client, cookie: Option<String>, keyword: &str) -> Result<Vec<Track>, String> {
    let encoded = urlencoding::encode(keyword);
    let url = format!("https://music.163.com/api/search/get/web?s={}&type=1&limit=15&offset=0", encoded);
    let mut req = client.get(&url).header("User-Agent", UA).header("Referer", "https://music.163.com/");
    if let Some(c) = cookie {
        req = req.header("Cookie", c);
    }
    let text = req.send().await.map_err(|e| e.to_string())?.text().await.map_err(|e| e.to_string())?;
    let v: Value = serde_json::from_str(&text).map_err(|e| e.to_string())?;
    let songs = v["result"]["songs"].as_array().cloned().unwrap_or_default();

    let mut out = Vec::new();
    for s in songs {
        let Some(id) = s["id"].as_u64() else { continue };
        let title = s["name"].as_str().unwrap_or("未知歌曲").to_string();
        let artist = s["artists"]
            .as_array()
            .map(|arr| {
                arr.iter()
                    .filter_map(|a| a["name"].as_str())
                    .collect::<Vec<_>>()
                    .join(" / ")
            })
            .filter(|x| !x.is_empty())
            .unwrap_or_else(|| "未知歌手".to_string());
        let cover = s["album"]["picUrl"]
            .as_str()
            .unwrap_or("")
            .replacen("http://", "https://", 1);
        let duration_ms = s["duration"].as_u64().unwrap_or(0);
        out.push(Track {
            id: format!("NCM:{}", id),
            source: "NCM".to_string(),
            source_id: id.to_string(),
            title,
            artist,
            cover_url: cover,
            duration_ms,
            quality_tag: "NCM 320K".to_string(),
        });
    }
    Ok(out)
}

#[tauri::command]
async fn search_tracks(
    app: AppHandle,
    state: State<'_, AppState>,
    keyword: String,
    source_filter: Option<String>,
) -> Result<Vec<Track>, String> {
    let kw = keyword.trim().to_string();
    if kw.is_empty() {
        return Ok(vec![]);
    }
    state.log(&app, "INFO", "SEARCH", format!("聚合搜索: {} (filter={:?})", kw, source_filter));

    let filter = source_filter.as_deref();
    let mut results = Vec::new();

    if filter.is_none() || filter == Some("BILI") {
        match search_bili(&state.client, state.cookie_for("BILI"), &kw).await {
            Ok(list) => {
                state.log(&app, "INFO", "BILI", format!("搜索返回 {} 条", list.len()));
                results.extend(list);
            }
            Err(e) => state.log(&app, "ERROR", "BILI", format!("搜索失败: {}", e)),
        }
    }

    if filter.is_none() || filter == Some("NCM") {
        match search_ncm(&state.client, state.cookie_for("NCM"), &kw).await {
            Ok(list) => {
                state.log(&app, "INFO", "NCM", format!("搜索返回 {} 条", list.len()));
                results.extend(list);
            }
            Err(e) => state.log(&app, "ERROR", "NCM", format!("搜索失败: {}", e)),
        }
    }

    if filter.is_none() || filter == Some("QQ") {
        match online_library::search_qq(&state.client, state.cookie_for("QQ"), &kw).await {
            Ok(list) => {
                state.log(&app, "INFO", "QQ", format!("搜索返回 {} 条", list.len()));
                results.extend(list);
            }
            Err(e) if filter == Some("QQ") => return Err(e),
            Err(e) => state.log(&app, "ERROR", "QQ", format!("搜索失败: {e}")),
        }
    }

    Ok(results)
}

async fn resolve_bili_audio(client: &Client, cookie: Option<String>, bvid: &str) -> Result<(String, String), String> {
    let view_url = format!("https://api.bilibili.com/x/web-interface/view?bvid={}", bvid);
    let mut req = client.get(&view_url).header("User-Agent", UA).header("Referer", "https://www.bilibili.com/");
    if let Some(c) = &cookie {
        req = req.header("Cookie", c);
    }
    let view_text = req.send().await.map_err(|e| e.to_string())?.text().await.map_err(|e| e.to_string())?;
    let view_json: Value = serde_json::from_str(&view_text).map_err(|e| e.to_string())?;
    let cid = view_json["data"]["cid"]
        .as_u64()
        .ok_or_else(|| "B站视频缺少 cid".to_string())?;

    let play_url = format!(
        "https://api.bilibili.com/x/player/playurl?bvid={}&cid={}&fnval=16",
        bvid, cid
    );
    let mut preq = client.get(&play_url).header("User-Agent", UA).header("Referer", "https://www.bilibili.com/");
    if let Some(c) = &cookie {
        preq = preq.header("Cookie", c);
    }
    let play_text = preq.send().await.map_err(|e| e.to_string())?.text().await.map_err(|e| e.to_string())?;
    let play_json: Value = serde_json::from_str(&play_text).map_err(|e| e.to_string())?;

    let audios = play_json["data"]["dash"]["audio"]
        .as_array()
        .ok_or_else(|| "未返回 DASH 音频流".to_string())?;

    let best = audios
        .iter()
        .max_by_key(|a| a["bandwidth"].as_u64().unwrap_or(0))
        .ok_or_else(|| "DASH 音频列表为空".to_string())?;

    let audio_url = best["baseUrl"]
        .as_str()
        .or_else(|| best["base_url"].as_str())
        .ok_or_else(|| "缺少音频直链".to_string())?;

    Ok((audio_url.to_string(), "192K DASH".to_string()))
}

async fn resolve_ncm_audio(client: &Client, cookie: Option<String>, song_id: &str) -> Result<(String, String), String> {
    let url = format!("https://music.163.com/api/song/enhance/player/url?ids=[{}]&br=320000", song_id);
    let mut req = client.get(&url).header("User-Agent", UA).header("Referer", "https://music.163.com/");
    if let Some(c) = &cookie {
        req = req.header("Cookie", c);
    }
    let text = req.send().await.map_err(|e| e.to_string())?.text().await.map_err(|e| e.to_string())?;
    let v: Value = serde_json::from_str(&text).map_err(|e| e.to_string())?;
    let item = v["data"].as_array().and_then(|a| a.first());
    let stream_url = item
        .and_then(|i| i["url"].as_str())
        .filter(|s| !s.is_empty())
        .ok_or_else(|| "网易云无直链(VIP/版权受限)".to_string())?;
    let br = item.and_then(|i| i["br"].as_u64()).unwrap_or(128000);
    let tag = if br >= 999000 {
        "NCM FLAC"
    } else if br >= 320000 {
        "NCM 320K"
    } else {
        "NCM 128K"
    };
    Ok((stream_url.replacen("http://", "https://", 1), tag.to_string()))
}

#[tauri::command]
async fn resolve_track_stream(
    app: AppHandle,
    state: State<'_, AppState>,
    track: Track,
    auto_fallback: Option<bool>,
) -> Result<ResolvedStream, String> {
    if track.source == "LOCAL" {
        let path = local_library::registered_path(&state, &track.id)?;
        return register_stream(&state, ProxyTarget::Local(path), "LOCAL".into(), track.quality_tag);
    }
    state.log(&app, "INFO", &track.source, format!("解析音频流: {} ({})", track.title, track.source_id));

    let mut actual_source = track.source.clone();
    let direct = match track.source.as_str() {
        "BILI" => resolve_bili_audio(&state.client, state.cookie_for("BILI"), &track.source_id).await,
        "NCM" => resolve_ncm_audio(&state.client, state.cookie_for("NCM"), &track.source_id).await,
        "QQ" => online_library::resolve_qq(&state.client, state.cookie_for("QQ"), &track.source_id).await,
        other => Err(format!("暂不支持的音源: {}", other)),
    };
    let resolved = match direct {
        Err(reason) if matches!(track.source.as_str(), "NCM" | "QQ") && auto_fallback.unwrap_or(true) => {
            state.log(&app, "WARN", "PLAYER", format!("{} 音源不可用，尝试 B 站换源: {}", track.source, track.title));
            let cookie = state.cookie_for("BILI");
            let kw = format!("{} {}", track.title, track.artist);
            match search_bili(&state.client, cookie.clone(), &kw).await {
                Ok(list) if !list.is_empty() => match resolve_bili_audio(&state.client, cookie, &list[0].source_id).await {
                    Ok((url, _)) => {
                        actual_source = "BILI".to_string();
                        Ok((url, "BILI 换源".to_string()))
                    }
                    Err(e) => Err(format!("{reason}。B 站换源失败：{e}")),
                },
                _ => Err(format!("{reason}。B 站未找到可替换音源")),
            }
        }
        result => result,
    };

    let (real_url, tag) = match resolved {
        Ok(pair) => pair,
        Err(e) => {
            state.log(&app, "ERROR", "PLAYER", format!("解析失败 ({}): {}", track.title, e));
            return Err(e);
        }
    };

    let referer = online_library::referer(&actual_source).to_string();
    let cookie = if actual_source == "QQ" { None } else { state.cookie_for(&actual_source) };
    state.log(&app, "INFO", "PLAYER", format!("开始播放: {} [{}]", track.title, tag));
    register_stream(&state, ProxyTarget::Remote { url: real_url, referer, cookie }, actual_source, tag)
}

fn register_stream(state: &AppState, target: ProxyTarget, actual_source: String, tag: String) -> Result<ResolvedStream, String> {
    let key = uuid::Uuid::new_v4().to_string();
    let mut targets = state.targets.lock().map_err(|e| e.to_string())?;
    targets.insert(key.clone(), target);
    Ok(ResolvedStream {
        proxy_url: format!("http://127.0.0.1:{}/stream/{}", state.proxy_port, key),
        bitrate_tag: tag,
        actual_source,
    })
}

#[tauri::command]
async fn fetch_lyrics(app: AppHandle, state: State<'_, AppState>, track: Track) -> Result<Vec<LyricLine>, String> {
    if track.source == "LOCAL" {
        return Ok(local_library::local_lyrics(&state, &track.id));
    }
    let song_id = if track.source == "NCM" {
        Some(track.source_id.clone())
    } else {
        let clean_re = Regex::new(r"【.*?】|\[.*?]|（.*?）|\(.*?\)").unwrap();
        let cleaned = clean_re.replace_all(&track.title, " ").trim().to_string();
        let kw = if cleaned.is_empty() { track.title.clone() } else { cleaned };
        search_ncm(&state.client, state.cookie_for("NCM"), &kw)
            .await
            .ok()
            .and_then(|v| v.first().map(|t| t.source_id.clone()))
    };

    let Some(id) = song_id else { return Ok(vec![]) };
    let url = format!("https://music.163.com/api/song/lyric?id={}&lv=1&tv=-1", id);
    let Ok(resp) = state.client.get(&url).header("User-Agent", UA).header("Referer", "https://music.163.com/").send().await else {
        return Ok(vec![]);
    };
    let Ok(text) = resp.text().await else { return Ok(vec![]) };
    let Ok(v) = serde_json::from_str::<Value>(&text) else { return Ok(vec![]) };
    let lines = parse_lrc(v["lrc"]["lyric"].as_str().unwrap_or(""));
    if !lines.is_empty() {
        state.log(&app, "INFO", "LYRIC", format!("已加载歌词: {} ({} 行)", track.title, lines.len()));
    }
    Ok(lines)
}

fn parse_lrc(raw: &str) -> Vec<LyricLine> {
    let line_re = Regex::new(r"\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]").unwrap();
    let mut lines = Vec::new();
    for row in raw.lines() {
        let content = line_re.replace_all(row, "").trim().to_string();
        if content.is_empty() {
            continue;
        }
        for cap in line_re.captures_iter(row) {
            let min: u64 = cap[1].parse().unwrap_or(0);
            let sec: u64 = cap[2].parse().unwrap_or(0);
            let ms: u64 = cap.get(3).map(|m| {
                let s = m.as_str();
                let n: u64 = s.parse().unwrap_or(0);
                match s.len() {
                    1 => n * 100,
                    2 => n * 10,
                    _ => n,
                }
            }).unwrap_or(0);
            lines.push(LyricLine {
                time_ms: min * 60_000 + sec * 1_000 + ms,
                text: content.clone(),
            });
        }
    }
    lines.sort_by_key(|l| l.time_ms);
    lines
}


#[tauri::command]
async fn open_login_window(app: AppHandle, state: State<'_, AppState>, source: String) -> Result<(), String> {
    let (label, title, login_url) = match source.as_str() {
        "BILI" => ("login-bili", "登录哔哩哔哩 · 登录后点击「捕获登录凭证」", "https://passport.bilibili.com/login"),
        "NCM" => ("login-ncm", "登录网易云音乐 · 登录后点击「捕获登录凭证」", "https://music.163.com/#/login"),
        "QQ" => ("login-qq", "登录 QQ 音乐 · 登录后点击「捕获登录凭证」", "https://y.qq.com/"),
        _ => return Err(format!("未知音源: {}", source)),
    };

    if let Some(existing) = app.get_webview_window(label) {
        let _ = existing.set_focus();
        return Ok(());
    }

    let parsed = url::Url::parse(login_url).map_err(|e| e.to_string())?;
    tauri::WebviewWindowBuilder::new(&app, label, tauri::WebviewUrl::External(parsed))
        .title(title)
        .inner_size(980.0, 720.0)
        .center()
        .build()
        .map_err(|e| e.to_string())?;

    state.log(&app, "INFO", "AUTH", format!("已拉起 {} 原生登录窗口", source));
    Ok(())
}

#[tauri::command]
async fn capture_login_cookies(app: AppHandle, state: State<'_, AppState>, source: String) -> Result<bool, String> {
    let (label, target_url, key_name) = match source.as_str() {
        "BILI" => ("login-bili", "https://www.bilibili.com/", "SESSDATA="),
        "NCM" => ("login-ncm", "https://music.163.com/", "MUSIC_U="),
        "QQ" => ("login-qq", "https://y.qq.com/", "qm_keyst="),
        _ => return Err(format!("未知音源: {}", source)),
    };

    let Some(win) = app.get_webview_window(label) else {
        return Err("请先点击「拉起登录窗口」并完成登录".to_string());
    };

    let parsed = url::Url::parse(target_url).map_err(|e| e.to_string())?;
    let cookies = win.cookies_for_url(parsed).map_err(|e| e.to_string())?;
    let cookie_str = cookies
        .iter()
        .map(|c| format!("{}={}", c.name(), c.value()))
        .collect::<Vec<_>>()
        .join("; ");

    if !cookie_str.contains(key_name) {
        state.log(&app, "WARN", "AUTH", format!("暂未检测到 {} 核心登录凭证 ({})，请确认已在窗口内登录成功", source, key_name));
        return Ok(false);
    }

    if let Ok(mut map) = state.cookies.lock() {
        map.insert(source.clone(), cookie_str);
    }
    state.save_cookies_disk();
    let _ = win.close();
    state.log(&app, "INFO", "AUTH", format!("成功捕获 {} 登录凭证并已持久化保存", source));
    Ok(true)
}
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct UpdateInfo {
    pub current_version: String,
    pub latest_version: String,
    pub has_update: bool,
    pub release_notes: String,
    pub download_url: String,
}

fn is_newer_version(latest: &str, current: &str) -> bool {
    let parse = |s: &str| -> Vec<u32> {
        s.trim_start_matches(['v', 'V'])
            .split('.')
            .filter_map(|p| p.parse::<u32>().ok())
            .collect()
    };
    let l = parse(latest);
    let c = parse(current);
    let max_len = l.len().max(c.len());
    for i in 0..max_len {
        let lv = *l.get(i).unwrap_or(&0);
        let cv = *c.get(i).unwrap_or(&0);
        if lv != cv {
            return lv > cv;
        }
    }
    false
}

#[tauri::command]
async fn check_app_update(app: AppHandle, state: State<'_, AppState>) -> Result<UpdateInfo, String> {
    let current = app.package_info().version.to_string();
    let api_url = "https://api.github.com/repos/Opendhuh/fieldnote-music/releases/latest";

    state.log(&app, "INFO", "UPDATE", format!("正在检查更新 (当前版本 v{})...", current));

    let resp = state
        .client
        .get(api_url)
        .header("User-Agent", UA)
        .header("Accept", "application/vnd.github+json")
        .send()
        .await
        .map_err(|e| format!("网络请求失败: {}", e))?;

    if !resp.status().is_success() {
        return Err(format!("GitHub API 返回状态码: {}", resp.status()));
    }

    let v: Value = resp.json().await.map_err(|e| format!("解析版本信息失败: {}", e))?;
    let tag_name = v["tag_name"].as_str().unwrap_or(current.as_str()).to_string();
    let release_notes = v["body"].as_str().unwrap_or("暂无更新说明").to_string();
    let html_url = v["html_url"]
        .as_str()
        .unwrap_or("https://github.com/Opendhuh/fieldnote-music/releases")
        .to_string();

    // 优先匹配 Windows 安装包 (.exe)，找不到则回退到 Release 页面
    let download_url = v["assets"]
        .as_array()
        .and_then(|arr| {
            arr.iter().find_map(|a| {
                let name = a["name"].as_str().unwrap_or("").to_lowercase();
                if name.ends_with(".exe") {
                    a["browser_download_url"].as_str().map(|s| s.to_string())
                } else {
                    None
                }
            })
        })
        .unwrap_or(html_url);

    let has_update = is_newer_version(&tag_name, current.as_str());
    state.log(
        &app,
        "INFO",
        "UPDATE",
        if has_update {
            format!("发现新版本: {} (当前 v{})", tag_name, current)
        } else {
            format!("当前已是最新版本 (v{})", current)
        },
    );

    Ok(UpdateInfo {
        current_version: format!("v{}", current),
        latest_version: tag_name,
        has_update,
        release_notes,
        download_url,
    })
}

#[tauri::command]
fn open_external_url(url: String) -> Result<(), String> {
    if !url.starts_with("https://") && !url.starts_with("http://") {
        return Err("仅支持打开 http/https 链接".to_string());
    }
    #[cfg(target_os = "windows")]
    {
        std::process::Command::new("cmd")
            .args(["/C", "start", "", &url])
            .spawn()
            .map_err(|e| e.to_string())?;
    }
    Ok(())
}
#[cfg_attr(mobile, tauri::mobile_entry_point)]
#[tauri::command]
fn set_mini_player(window: WebviewWindow, state: State<'_, AppState>, enabled: bool) -> Result<(), String> {
    let mut saved = state.main_window_layout.lock().map_err(|e| e.to_string())?;
    let error = |e: tauri::Error| e.to_string();
    if enabled && saved.is_none() {
        let layout = MainWindowLayout {
            position: window.outer_position().map_err(error)?,
            size: window.inner_size().map_err(error)?,
            maximized: window.is_maximized().map_err(error)?,
        };
        window.unmaximize().map_err(error)?;
        window.set_min_size(Some(LogicalSize::new(360, 210))).map_err(error)?;
        window.set_size(LogicalSize::new(460, 260)).map_err(error)?;
        window.set_always_on_top(true).map_err(error)?;
        *saved = Some(layout);
    } else if !enabled {
        if let Some(layout) = saved.as_ref() {
            window.set_always_on_top(false).map_err(error)?;
            window.set_min_size(Some(LogicalSize::new(1024, 680))).map_err(error)?;
            window.set_size(layout.size).map_err(error)?;
            window.set_position(layout.position).map_err(error)?;
            if layout.maximized {
                window.maximize().map_err(error)?;
            }
            *saved = None;
        }
    }
    Ok(())
}

#[tauri::command]
fn set_desk_immersive(window: WebviewWindow, enabled: bool) -> Result<(), String> {
    #[cfg(windows)]
    window.set_shadow(!enabled).map_err(|e| e.to_string())?;
    window.set_decorations(!enabled).map_err(|e| e.to_string())
}

pub fn run() {
    tauri::Builder::default()
        .setup(|app| {
            let client = Client::builder().connect_timeout(std::time::Duration::from_secs(10))
                .read_timeout(std::time::Duration::from_secs(20)).build()?;
            let targets = Arc::new(Mutex::new(HashMap::new()));
            let proxy_state = ProxyState {
                client: client.clone(),
                targets: targets.clone(),
            };

            let listener = std::net::TcpListener::bind("127.0.0.1:0").expect("bind local proxy");
            listener.set_nonblocking(true).expect("nonblocking");
            let proxy_port = listener.local_addr().unwrap().port();

            tauri::async_runtime::spawn(async move {
                let tokio_listener = tokio::net::TcpListener::from_std(listener).unwrap();
                let router = Router::new()
                    .route("/stream/:id", get(proxy_stream_handler))
                    .with_state(proxy_state);
                let _ = axum::serve(tokio_listener, router).await;
            });

            let data_dir = app.path().app_data_dir()?;
            fs::create_dir_all(&data_dir)?;

            let loaded_cookies: HashMap<String, String> = fs::read_to_string(data_dir.join("cookies.json"))
                .ok()
                .and_then(|s| serde_json::from_str(&s).ok())
                .unwrap_or_default();

            let state = AppState {
                client,
                proxy_port,
                targets,
                cookies: Arc::new(Mutex::new(loaded_cookies)),
                logs: Arc::new(Mutex::new(Vec::new())),
                data_dir,
                local_library_lock: Mutex::new(()),
                main_window_layout: Mutex::new(None),
            };

            state.log(
                app.handle(),
                "INFO",
                "SYS",
                format!("Fieldnote Music Desktop v{} 启动 · 本地流代理端口 {}", app.package_info().version, proxy_port),
            );

            app.manage(state);

            // System Tray (Windows 11)
            let show_i = MenuItem::with_id(app, "show", "显示主控制台", true, None::<&str>)?;
            let previous_i = MenuItem::with_id(app, "previous", "上一首", true, None::<&str>)?;
            let play_i = MenuItem::with_id(app, "toggle", "播放 / 暂停", true, None::<&str>)?;
            let next_i = MenuItem::with_id(app, "next", "下一首", true, None::<&str>)?;
            let quit_i = MenuItem::with_id(app, "quit", "退出 Fieldnote Music", true, None::<&str>)?;
            let menu = Menu::with_items(app, &[&show_i, &previous_i, &play_i, &next_i, &quit_i])?;

            if let Some(icon) = app.default_window_icon().cloned() {
                let _ = TrayIconBuilder::new()
                    .icon(icon)
                    .tooltip("Fieldnote Music · Desktop Console")
                    .menu(&menu)
                    .show_menu_on_left_click(false)
                    .on_menu_event(|app, event| match event.id.as_ref() {
                        "show" => {
                            if let Some(w) = app.get_webview_window("main") {
                                let _ = w.show();
                                let _ = w.unminimize();
                                let _ = w.set_focus();
                            }
                        }
                        "quit" => {
                            app.exit(0);
                        }
                        action @ ("previous" | "toggle" | "next") => {
                            let _ = app.emit_to("main", "fieldnote-media-action", action);
                        }
                        _ => {}
                    })
                    .on_tray_icon_event(|tray, event| {
                        if let TrayIconEvent::Click {
                            button: MouseButton::Left,
                            button_state: MouseButtonState::Up,
                            ..
                        } = event
                        {
                            let app = tray.app_handle();
                            if let Some(w) = app.get_webview_window("main") {
                                let _ = w.show();
                                let _ = w.unminimize();
                                let _ = w.set_focus();
                            }
                        }
                    })
                    .build(app);
            }

            Ok(())
        })
        .on_window_event(|window, event| {
            if let WindowEvent::CloseRequested { api, .. } = event {
                if window.label() == "main" {
                    let _ = window.hide();
                    api.prevent_close();
                }
            }
       })
        .invoke_handler(tauri::generate_handler![
            get_logs,
            clear_logs,
            append_frontend_log,
            get_auth_status,
            save_cookie,
            search_tracks,
            resolve_track_stream,
            fetch_lyrics,
            open_login_window,
            capture_login_cookies,
            check_app_update,
            open_external_url,
            set_mini_player,
            set_desk_immersive,
            local_library::pick_local_paths,
            local_library::local_tracks,
            local_library::import_local_paths,
            online_library::bili_favorite_folders,
            online_library::import_online_playlist
        ])
        .run(tauri::generate_context!())
        .expect("error while running Fieldnote Music Desktop");
}
