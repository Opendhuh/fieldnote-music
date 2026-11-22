use super::{AppState, Track, UA};
use reqwest::{Client, RequestBuilder};
use serde::Serialize;
use serde_json::{json, Value};
use tauri::State;
use url::Url;

const QQ_API: &str = "https://u.y.qq.com/cgi-bin/musicu.fcg";

pub fn referer(source: &str) -> &str {
    match source {
        "BILI" => "https://www.bilibili.com/",
        "QQ" => "https://y.qq.com/",
        _ => "https://music.163.com/",
    }
}

fn headers(request: RequestBuilder, source: &str, cookie: Option<&str>) -> RequestBuilder {
    let request = request
        .header("User-Agent", UA)
        .header("Referer", referer(source));
    match cookie {
        Some(cookie) => request.header("Cookie", cookie),
        None => request,
    }
}

async fn response(request: RequestBuilder) -> Result<Value, String> {
    let error = |e: reqwest::Error| e.without_url().to_string();
    let body = request
        .send()
        .await
        .map_err(error)?
        .error_for_status()
        .map_err(error)?
        .text()
        .await
        .map_err(error)?;
    serde_json::from_str(&body).map_err(|_| "音源返回了无法识别的数据".into())
}

fn value_id(value: &Value) -> Option<String> {
    value
        .as_str()
        .filter(|s| !s.is_empty())
        .map(String::from)
        .or_else(|| value.as_u64().map(|n| n.to_string()))
}

fn artists(list: &Value) -> String {
    let names = list
        .as_array()
        .into_iter()
        .flatten()
        .filter_map(|item| item["name"].as_str())
        .collect::<Vec<_>>()
        .join(" / ");
    if names.is_empty() {
        "未知歌手".into()
    } else {
        names
    }
}

fn qq_track(song: &Value) -> Option<Track> {
    let mid = value_id(&song["mid"]).or_else(|| value_id(&song["songmid"]))?;
    let album_mid = song["album"]["mid"]
        .as_str()
        .or_else(|| song["albummid"].as_str())
        .filter(|s| !s.is_empty());
    Some(Track {
        id: format!("QQ:{mid}"),
        source: "QQ".into(),
        source_id: mid,
        title: song["name"]
            .as_str()
            .or_else(|| song["songname"].as_str())
            .unwrap_or("未知歌曲")
            .into(),
        artist: artists(&song["singer"]),
        cover_url: album_mid
            .map(|mid| format!("https://y.gtimg.cn/music/photo_new/T002R300x300M000{mid}.jpg"))
            .unwrap_or_default(),
        duration_ms: song["interval"].as_u64().unwrap_or(0).saturating_mul(1000),
        quality_tag: "QQ AUDIO".into(),
    })
}

pub async fn search_qq(
    client: &Client,
    cookie: Option<String>,
    keyword: &str,
) -> Result<Vec<Track>, String> {
    let request = client.post(QQ_API).json(&json!({
        "comm": {"ct": "19", "cv": "1859", "uin": "0"},
        "req": {
            "method": "DoSearchForQQMusicDesktop",
            "module": "music.search.SearchCgiService",
            "param": {"query": keyword, "num_per_page": 15, "page_num": 1, "search_type": 0}
        }
    }));
    let data = response(headers(request, "QQ", cookie.as_deref())).await?;
    if data["req"]["code"].as_i64() != Some(0) {
        return Err("QQ 音乐搜索请求失败".into());
    }
    Ok(data["req"]["data"]["body"]["song"]["list"]
        .as_array()
        .into_iter()
        .flatten()
        .filter_map(qq_track)
        .collect())
}

pub async fn resolve_qq(
    client: &Client,
    cookie: Option<String>,
    mid: &str,
) -> Result<(String, String), String> {
    let uin = cookie
        .as_deref()
        .into_iter()
        .flat_map(|value| value.split(';'))
        .find_map(|field| field.trim().strip_prefix("uin="))
        .unwrap_or("0")
        .trim_start_matches('o');
    let request = client.post(QQ_API).json(&json!({
        "req_0": {
            "module": "vkey.GetVkeyServer", "method": "CgiGetVkey",
            "param": {"guid": "10000", "songmid": [mid], "songtype": [0],
                      "uin": uin, "loginflag": 1, "platform": "20"}
        }
    }));
    let data = response(headers(request, "QQ", cookie.as_deref())).await?;
    let details = &data["req_0"]["data"];
    let relative = details["midurlinfo"][0]["purl"]
        .as_str()
        .filter(|p| !p.is_empty())
        .ok_or("QQ 音乐未返回可播放音频，请检查账号登录和该曲目的播放权限")?;
    let base = details["sip"]
        .as_array()
        .into_iter()
        .flatten()
        .filter_map(Value::as_str)
        .filter_map(|s| Url::parse(s).ok())
        .find(|url| allowed_host(url, "qq.com"))
        .unwrap_or_else(|| Url::parse("https://ws.stream.qqmusic.qq.com/").unwrap());
    let url = base
        .join(relative)
        .map_err(|_| "QQ 音乐返回了无效音频地址")?;
    if !allowed_host(&url, "qq.com") {
        return Err("QQ 音乐返回了无法识别的音频地址".into());
    }
    Ok((url.to_string(), "QQ AUDIO".into()))
}

fn allowed_host(url: &Url, domain: &str) -> bool {
    url.scheme() == "https"
        && url.username().is_empty()
        && url.password().is_none()
        && url
            .host_str()
            .is_some_and(|host| host == domain || host.ends_with(&format!(".{domain}")))
}

async fn playlist_id(input: &str, source: &str) -> Result<String, String> {
    let input = input.trim();
    if !input.is_empty() && input.bytes().all(|b| b.is_ascii_digit()) {
        return Ok(input.into());
    }
    let link = input
        .split_whitespace()
        .find(|word| word.starts_with("https://") || word.starts_with("http://"))
        .or_else(|| input.find("https://").map(|i| &input[i..]))
        .ok_or("请粘贴歌单分享链接或数字 ID")?;
    let mut url =
        Url::parse(link.trim_end_matches([')', '）', '。', '，'])).map_err(|_| "歌单链接无效")?;
    if url.scheme() == "http" {
        url.set_scheme("https").map_err(|_| "歌单链接无效")?;
    }
    let domain = match source {
        "BILI" => "bilibili.com",
        "NCM" => "163.com",
        _ => "qq.com",
    };
    let short_host = match source {
        "BILI" => "b23.tv",
        "NCM" => "163cn.tv",
        _ => "c6.y.qq.com",
    };
    if !allowed_host(&url, domain) && !allowed_host(&url, short_host) {
        return Err("链接和选定的音源不匹配".into());
    }
    if allowed_host(&url, short_host)
        || (source == "QQ" && url.path().starts_with("/base/fcgi-bin/u"))
    {
        let client = Client::builder()
            .timeout(std::time::Duration::from_secs(15))
            .redirect(reqwest::redirect::Policy::custom(move |attempt| {
                if attempt.previous().len() < 6
                    && (allowed_host(attempt.url(), domain)
                        || allowed_host(attempt.url(), short_host))
                {
                    attempt.follow()
                } else {
                    attempt.error("无法展开歌单短链接")
                }
            }))
            .build()
            .map_err(|e| e.to_string())?;
        url = client
            .get(url)
            .header("User-Agent", UA)
            .send()
            .await
            .map_err(|e| e.without_url().to_string())?
            .url()
            .clone();
    }
    // NetEase share links can carry the route inside the fragment.
    let route = if let Some(fragment) = url.fragment().filter(|f| f.starts_with('/')) {
        url.join(fragment).map_err(|_| "歌单链接无效")?
    } else {
        url
    };
    let query_keys: &[&str] = match source {
        "BILI" => &["fid", "media_id"],
        "QQ" => &["id", "disstid"],
        _ => &["id"],
    };
    let as_id = |value: &str| !value.is_empty() && value.bytes().all(|b| b.is_ascii_digit());
    if let Some((_, id)) = route
        .query_pairs()
        .find(|(key, value)| query_keys.contains(&key.as_ref()) && as_id(value))
    {
        return Ok(id.into_owned());
    }
    if let Some(segment) = route
        .path_segments()
        .and_then(|mut parts| parts.next_back())
    {
        let id = if source == "BILI" {
            segment.strip_prefix("ml")
        } else {
            Some(segment)
        };
        if let Some(id) = id.filter(|id| as_id(id)) {
            return Ok(id.into());
        }
    }
    Err("未识别到歌单 ID".into())
}

#[derive(Serialize)]
pub struct OnlinePlaylist {
    name: String,
    tracks: Vec<Track>,
}

#[derive(Serialize)]
pub struct BiliFolder {
    id: String,
    title: String,
    count: u64,
}

#[tauri::command]
pub async fn bili_favorite_folders(state: State<'_, AppState>) -> Result<Vec<BiliFolder>, String> {
    let cookie = state
        .cookie_for("BILI")
        .filter(|cookie| cookie.contains("SESSDATA="))
        .ok_or("请先在音源与日志页登录 B 站")?;
    let nav = response(headers(
        state
            .client
            .get("https://api.bilibili.com/x/web-interface/nav"),
        "BILI",
        Some(&cookie),
    ))
    .await?;
    let uid = value_id(&nav["data"]["mid"]).ok_or("B 站登录已失效，请重新登录")?;
    let request = state
        .client
        .get("https://api.bilibili.com/x/v3/fav/folder/created/list-all")
        .query(&[("up_mid", uid)]);
    let data = response(headers(request, "BILI", Some(&cookie))).await?;
    if data["code"].as_i64() != Some(0) {
        return Err("B 站收藏夹读取失败".into());
    }
    Ok(data["data"]["list"]
        .as_array()
        .into_iter()
        .flatten()
        .filter_map(|item| {
            Some(BiliFolder {
                id: value_id(&item["id"])?,
                title: item["title"].as_str().unwrap_or("未命名收藏夹").into(),
                count: item["media_count"].as_u64().unwrap_or(0),
            })
        })
        .collect())
}

async fn bili_playlist(
    client: &Client,
    cookie: Option<&str>,
    id: &str,
) -> Result<OnlinePlaylist, String> {
    let mut name = format!("B 站收藏夹 {id}");
    let mut tracks = Vec::new();
    // Match the Android import limits.
    for page in 1..=2 {
        let request = client
            .get("https://api.bilibili.com/x/v3/fav/resource/list")
            .query(&[
                ("media_id", id),
                ("pn", &page.to_string()),
                ("ps", "20"),
                ("platform", "web"),
            ]);
        let data = response(headers(request, "BILI", cookie)).await?;
        let data = data["data"]
            .as_object()
            .ok_or("无法读取 B 站收藏夹，请确认访问权限")?;
        if page == 1 {
            if let Some(title) = data.get("info").and_then(|info| info["title"].as_str()) {
                name = title.into();
            }
        }
        for item in data
            .get("medias")
            .and_then(Value::as_array)
            .into_iter()
            .flatten()
        {
            if let Some(bvid) = item["bvid"].as_str().filter(|id| !id.is_empty()) {
                tracks.push(Track {
                    id: format!("BILI:{bvid}"),
                    source: "BILI".into(),
                    source_id: bvid.into(),
                    title: item["title"].as_str().unwrap_or("未知视频").into(),
                    artist: item["upper"]["name"].as_str().unwrap_or("UP 主").into(),
                    cover_url: item["cover"]
                        .as_str()
                        .unwrap_or("")
                        .replacen("http://", "https://", 1),
                    duration_ms: item["duration"].as_u64().unwrap_or(0).saturating_mul(1000),
                    quality_tag: "192K DASH".into(),
                });
            }
        }
        if data.get("has_more").and_then(Value::as_bool) != Some(true) {
            break;
        }
    }
    Ok(OnlinePlaylist { name, tracks })
}

async fn ncm_playlist(
    client: &Client,
    cookie: Option<&str>,
    id: &str,
) -> Result<OnlinePlaylist, String> {
    let request = client
        .get("https://music.163.com/api/v6/playlist/detail")
        .query(&[("id", id), ("n", "50")]);
    let data = response(headers(request, "NCM", cookie)).await?;
    let playlist = &data["playlist"];
    let songs = playlist["tracks"]
        .as_array()
        .ok_or("无法读取网易云歌单，请确认访问权限")?;
    let name = playlist["name"]
        .as_str()
        .map(String::from)
        .unwrap_or_else(|| format!("网易云歌单 {id}"));
    let tracks = songs
        .iter()
        .filter_map(|song| {
            let id = value_id(&song["id"])?;
            Some(Track {
                id: format!("NCM:{id}"),
                source: "NCM".into(),
                source_id: id,
                title: song["name"].as_str().unwrap_or("未知歌曲").into(),
                artist: artists(&song["ar"]),
                cover_url: song["al"]["picUrl"]
                    .as_str()
                    .unwrap_or("")
                    .replacen("http://", "https://", 1),
                duration_ms: song["dt"].as_u64().unwrap_or(0),
                quality_tag: "NCM 320K".into(),
            })
        })
        .collect();
    Ok(OnlinePlaylist { name, tracks })
}

async fn qq_playlist(
    client: &Client,
    cookie: Option<&str>,
    id: &str,
) -> Result<OnlinePlaylist, String> {
    let request = client
        .get("https://c.y.qq.com/qzone/fcg-bin/fcg_ucc_getcdinfo_byids_cp.fcg")
        .query(&[
            ("disstid", id),
            ("type", "1"),
            ("json", "1"),
            ("onlysong", "0"),
            ("format", "json"),
            ("utf8", "1"),
            ("outCharset", "utf-8"),
        ]);
    let data = response(headers(request, "QQ", cookie)).await?;
    let playlist = &data["cdlist"][0];
    let songs = playlist["songlist"]
        .as_array()
        .ok_or("无法读取 QQ 音乐歌单，请确认访问权限")?;
    let name = playlist["dissname"]
        .as_str()
        .map(String::from)
        .unwrap_or_else(|| format!("QQ 音乐歌单 {id}"));
    Ok(OnlinePlaylist {
        name,
        tracks: songs.iter().filter_map(qq_track).collect(),
    })
}

#[tauri::command]
pub async fn import_online_playlist(
    state: State<'_, AppState>,
    source: String,
    input: String,
) -> Result<OnlinePlaylist, String> {
    if !["BILI", "NCM", "QQ"].contains(&source.as_str()) {
        return Err("请选择支持的歌单来源".into());
    }
    let id = playlist_id(&input, &source).await?;
    let cookie = state.cookie_for(&source);
    match source.as_str() {
        "BILI" => bili_playlist(&state.client, cookie.as_deref(), &id).await,
        "NCM" => ncm_playlist(&state.client, cookie.as_deref(), &id).await,
        _ => qq_playlist(&state.client, cookie.as_deref(), &id).await,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn extracts_playlist_ids_from_share_links() {
        assert_eq!(
            playlist_id(
                "分享 https://space.bilibili.com/123/favlist?fid=456",
                "BILI"
            )
            .await
            .unwrap(),
            "456"
        );
        assert_eq!(
            playlist_id("https://music.163.com/#/playlist?id=123456", "NCM")
                .await
                .unwrap(),
            "123456"
        );
        assert_eq!(
            playlist_id("https://y.qq.com/n/ryqq/playlist/789", "QQ")
                .await
                .unwrap(),
            "789"
        );
        assert!(playlist_id("https://notqq.com/playlist/789", "QQ")
            .await
            .is_err());
    }

    #[test]
    fn reads_qq_search_and_playlist_track_shapes() {
        let search = json!({"mid": "m123", "name": "标题", "album": {"mid": "a123"},
            "singer": [{"name": "歌手"}], "interval": 42});
        let playlist = json!({"songmid": "m123", "songname": "标题", "albummid": "a123",
            "singer": [{"name": "歌手"}], "interval": 42});
        let (a, b) = (qq_track(&search).unwrap(), qq_track(&playlist).unwrap());
        assert_eq!(a.id, "QQ:m123");
        assert_eq!(a.id, b.id);
        assert_eq!(a.cover_url, b.cover_url);
        assert_eq!(a.duration_ms, 42_000);
    }
}
