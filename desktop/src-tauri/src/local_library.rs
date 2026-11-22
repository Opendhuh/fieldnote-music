use super::{parse_lrc, AppState, LyricLine, Track};
use axum::{
    body::Body,
    http::{header, HeaderMap, StatusCode},
    response::Response,
};
use std::{
    collections::BTreeMap,
    fs,
    io::{ErrorKind, Read},
    path::{Path, PathBuf},
};
use tauri::{State, WebviewWindow};
use tokio::io::{AsyncReadExt, AsyncSeekExt};

type Library = BTreeMap<String, Track>;

fn read_library(path: &Path) -> Result<Library, String> {
    match fs::read(path) {
        Ok(bytes) => serde_json::from_slice(&bytes).map_err(|e| format!("本地曲库读取失败：{e}")),
        Err(e) if e.kind() == ErrorKind::NotFound => Ok(Library::new()),
        Err(e) => Err(format!("本地曲库读取失败：{e}")),
    }
}

fn track_from_path(path: &Path) -> Option<Track> {
    let extension = path.extension()?.to_str()?.to_ascii_lowercase();
    const FORMATS: &[&str] = &["mp3", "flac", "m4a", "aac", "wav", "ogg", "opus", "wma"];
    if !FORMATS.contains(&extension.as_str()) {
        return None;
    }
    let path = path.canonicalize().ok()?;
    let name = path.file_stem()?.to_str()?;
    let (artist, title) = name.split_once(" - ").unwrap_or(("未知歌手", name));
    let source_id = path.to_str()?.to_owned();
    #[cfg(windows)]
    let (tag_title, tag_artist, duration_ms) = windows_tags(&path);
    #[cfg(not(windows))]
    let (tag_title, tag_artist, duration_ms) = (None, None, 0);
    Some(Track {
        id: format!("LOCAL:{source_id}"),
        source: "LOCAL".into(),
        source_id,
        title: tag_title.unwrap_or_else(|| title.into()),
        artist: tag_artist.unwrap_or_else(|| artist.into()),
        cover_url: String::new(),
        duration_ms,
        quality_tag: extension.to_ascii_uppercase(),
    })
}

#[cfg(windows)]
fn windows_tags(path: &Path) -> (Option<String>, Option<String>, u64) {
    use windows::{
        core::{HSTRING, PCWSTR},
        Win32::{
            Storage::EnhancedStorage::{PKEY_Media_Duration, PKEY_Music_Artist, PKEY_Title},
            System::Com::{CoInitializeEx, CoTaskMemFree, CoUninitialize, COINIT_MULTITHREADED},
            UI::Shell::{IShellItem2, SHCreateItemFromParsingName},
        },
    };
    let filename = HSTRING::from(path.as_os_str());
    unsafe {
        if CoInitializeEx(None, COINIT_MULTITHREADED).is_err() {
            return (None, None, 0);
        }
        let tags =
            SHCreateItemFromParsingName::<_, _, IShellItem2>(PCWSTR(filename.as_ptr()), None)
                .map(|item| {
                    let string = |key| {
                        let raw = item.GetString(key).ok()?;
                        let text = raw.to_string().ok();
                        CoTaskMemFree(Some(raw.0.cast()));
                        text.filter(|s| !s.trim().is_empty())
                    };
                    let duration = item.GetUInt64(&PKEY_Media_Duration).unwrap_or(0) / 10_000;
                    (string(&PKEY_Title), string(&PKEY_Music_Artist), duration)
                })
                .unwrap_or((None, None, 0));
        CoUninitialize();
        tags
    }
}

#[derive(serde::Serialize)]
pub struct ScanResult {
    tracks: Vec<Track>,
    added: usize,
    skipped: usize,
}

fn scan(paths: Vec<PathBuf>) -> (Library, usize) {
    let mut pending = paths;
    let mut found = Library::new();
    let mut skipped = 0;
    while let Some(path) = pending.pop() {
        let Ok(metadata) = fs::symlink_metadata(&path) else {
            skipped += 1;
            continue;
        };
        // Windows junctions are reparse points too. Avoid folder cycles during recursive scans.
        #[cfg(windows)]
        {
            use std::os::windows::fs::MetadataExt;
            if metadata.file_attributes() & 0x400 != 0 {
                skipped += 1;
                continue;
            }
        }
        if metadata.file_type().is_symlink() {
            skipped += 1;
        } else if metadata.is_dir() {
            match fs::read_dir(path) {
                Ok(entries) => {
                    for entry in entries {
                        match entry {
                            Ok(entry) => pending.push(entry.path()),
                            Err(_) => skipped += 1,
                        }
                    }
                }
                Err(_) => skipped += 1,
            }
        } else if metadata.is_file() {
            if let Some(track) = track_from_path(&path) {
                found.insert(track.id.clone(), track);
            } else {
                skipped += 1;
            }
        }
    }
    (found, skipped)
}

#[cfg(windows)]
fn choose_paths(owner: isize, folders: bool) -> Result<Vec<PathBuf>, String> {
    use windows::{
        core::{HSTRING, PCWSTR},
        Win32::{
            Foundation::{ERROR_CANCELLED, HWND},
            System::Com::{
                CoCreateInstance, CoInitializeEx, CoTaskMemFree, CoUninitialize,
                CLSCTX_INPROC_SERVER, COINIT_APARTMENTTHREADED,
            },
            UI::Shell::{
                FileOpenDialog, IFileOpenDialog, FOS_ALLOWMULTISELECT, FOS_FILEMUSTEXIST,
                FOS_FORCEFILESYSTEM, FOS_PATHMUSTEXIST, FOS_PICKFOLDERS, SIGDN_FILESYSPATH,
            },
        },
    };

    // Keep the shell dialog and its COM interfaces on this thread.
    unsafe {
        CoInitializeEx(None, COINIT_APARTMENTTHREADED)
            .ok()
            .map_err(|e| e.to_string())?;
    }
    let result = (|| -> windows::core::Result<Vec<PathBuf>> {
        unsafe {
            let dialog: IFileOpenDialog =
                CoCreateInstance(&FileOpenDialog, None, CLSCTX_INPROC_SERVER)?;
            let options = FOS_FORCEFILESYSTEM
                | FOS_PATHMUSTEXIST
                | FOS_ALLOWMULTISELECT
                | if folders {
                    FOS_PICKFOLDERS
                } else {
                    FOS_FILEMUSTEXIST
                };
            dialog.SetOptions(options)?;
            let title = HSTRING::from(if folders {
                "选择音乐文件夹"
            } else {
                "选择音频文件"
            });
            dialog.SetTitle(PCWSTR(title.as_ptr()))?;
            if let Err(e) = dialog.Show(Some(HWND(owner as *mut _))) {
                if e.code() == ERROR_CANCELLED.to_hresult() {
                    return Ok(Vec::new());
                }
                return Err(e);
            }
            let items = dialog.GetResults()?;
            let mut paths = Vec::new();
            for i in 0..items.GetCount()? {
                let raw_path = items.GetItemAt(i)?.GetDisplayName(SIGDN_FILESYSPATH)?;
                let decoded = raw_path.to_string();
                CoTaskMemFree(Some(raw_path.0.cast()));
                paths.push(PathBuf::from(decoded?));
            }
            Ok(paths)
        }
    })();
    unsafe { CoUninitialize() };
    result.map_err(|e| e.to_string())
}

#[tauri::command]
pub async fn pick_local_paths(
    window: WebviewWindow,
    folders: bool,
) -> Result<Vec<PathBuf>, String> {
    #[cfg(windows)]
    {
        let owner = window.hwnd().map_err(|e| e.to_string())?.0 as isize;
        tauri::async_runtime::spawn_blocking(move || choose_paths(owner, folders))
            .await
            .map_err(|e| e.to_string())?
    }
    #[cfg(not(windows))]
    {
        let _ = (window, folders);
        Err("请将音频文件或文件夹拖入窗口".into())
    }
}

#[tauri::command]
pub fn local_tracks(state: State<'_, AppState>) -> Result<Vec<Track>, String> {
    Ok(read_library(&state.data_dir.join("local-library.json"))?
        .into_values()
        .collect())
}

#[tauri::command]
pub async fn import_local_paths(
    state: State<'_, AppState>,
    paths: Vec<PathBuf>,
) -> Result<ScanResult, String> {
    let (found, skipped) = tauri::async_runtime::spawn_blocking(move || scan(paths))
        .await
        .map_err(|e| e.to_string())?;
    let _guard = state.local_library_lock.lock().map_err(|e| e.to_string())?;
    let file = state.data_dir.join("local-library.json");
    let mut library = read_library(&file)?;
    let original_count = library.len();
    library.extend(found);
    let added = library.len() - original_count;
    if added > 0 {
        let temp = file.with_extension("json.tmp");
        let bytes = serde_json::to_vec(&library).map_err(|e| e.to_string())?;
        fs::write(&temp, bytes)
            .and_then(|_| fs::rename(temp, file))
            .map_err(|e| format!("本地曲库保存失败：{e}"))?;
    }
    Ok(ScanResult {
        tracks: library.into_values().collect(),
        added,
        skipped,
    })
}

pub(super) fn registered_path(state: &AppState, id: &str) -> Result<PathBuf, String> {
    let library = read_library(&state.data_dir.join("local-library.json"))?;
    let track = library.get(id).ok_or("请先将该文件加入本地曲库")?;
    let path = PathBuf::from(&track.source_id);
    if !path.is_file() {
        return Err("音频文件已移动或不可访问，请重新导入".into());
    }
    Ok(path)
}

pub fn local_lyrics(state: &AppState, id: &str) -> Vec<LyricLine> {
    let Ok(path) = registered_path(state, id) else {
        return Vec::new();
    };
    let Ok(file) = fs::File::open(path.with_extension("lrc")) else {
        return Vec::new();
    };
    let mut text = String::new();
    if Read::take(file, 256 * 1024)
        .read_to_string(&mut text)
        .is_err()
    {
        return Vec::new();
    }
    parse_lrc(text.trim_start_matches('\u{feff}'))
}

fn byte_range(header: &str, length: u64) -> Option<(u64, u64)> {
    let (from, to) = header.strip_prefix("bytes=")?.split_once('-')?;
    let last = length.checked_sub(1)?;
    if from.is_empty() {
        let suffix = to.parse::<u64>().ok()?.min(length);
        return (suffix > 0).then_some((length - suffix, last));
    }
    let start = from.parse::<u64>().ok()?;
    let end = if to.is_empty() {
        last
    } else {
        to.parse::<u64>().ok()?.min(last)
    };
    (start <= end).then_some((start, end))
}

pub async fn stream_file(path: &Path, headers: &HeaderMap) -> Response {
    let response = Response::builder().header(header::ACCESS_CONTROL_ALLOW_ORIGIN, "*");
    let Ok(mut file) = tokio::fs::File::open(path).await else {
        return response
            .status(StatusCode::NOT_FOUND)
            .body(Body::empty())
            .unwrap();
    };
    let Ok(metadata) = file.metadata().await else {
        return response
            .status(StatusCode::NOT_FOUND)
            .body(Body::empty())
            .unwrap();
    };
    let length = metadata.len();
    let extension = path
        .extension()
        .and_then(|ext| ext.to_str())
        .unwrap_or("")
        .to_ascii_lowercase();
    let content_type = match extension.as_str() {
        "mp3" => "audio/mpeg",
        "flac" => "audio/flac",
        "m4a" => "audio/mp4",
        "aac" => "audio/aac",
        "wav" => "audio/wav",
        "ogg" | "opus" => "audio/ogg",
        "wma" => "audio/x-ms-wma",
        _ => "application/octet-stream",
    };
    let response = response
        .header(header::ACCEPT_RANGES, "bytes")
        .header(header::CONTENT_TYPE, content_type);
    let (response, count) = if let Some(range) = headers.get(header::RANGE) {
        let Some((start, end)) = range
            .to_str()
            .ok()
            .and_then(|value| byte_range(value, length))
        else {
            return response
                .status(StatusCode::RANGE_NOT_SATISFIABLE)
                .header(header::CONTENT_RANGE, format!("bytes */{length}"))
                .body(Body::empty())
                .unwrap();
        };
        if file.seek(std::io::SeekFrom::Start(start)).await.is_err() {
            return response
                .status(StatusCode::INTERNAL_SERVER_ERROR)
                .body(Body::empty())
                .unwrap();
        }
        (
            response.status(StatusCode::PARTIAL_CONTENT).header(
                header::CONTENT_RANGE,
                format!("bytes {start}-{end}/{length}"),
            ),
            end - start + 1,
        )
    } else {
        (response, length)
    };
    let stream =
        futures_util::stream::try_unfold(AsyncReadExt::take(file, count), |mut file| async move {
            let mut chunk = vec![0; 64 * 1024];
            let read = file.read(&mut chunk).await?;
            chunk.truncate(read);
            Ok::<_, std::io::Error>((read > 0).then_some((chunk, file)))
        });
    response
        .header(header::CONTENT_LENGTH, count)
        .body(Body::from_stream(stream))
        .unwrap()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn accepts_open_and_suffix_ranges_and_rejects_invalid_ranges() {
        assert_eq!(byte_range("bytes=4-", 10), Some((4, 9)));
        assert_eq!(byte_range("bytes=-3", 10), Some((7, 9)));
        assert_eq!(byte_range("bytes=0-100", 10), Some((0, 9)));
        assert_eq!(byte_range("bytes=10-", 10), None);
        assert_eq!(byte_range("bytes=0-2,4-6", 10), None);
    }

    #[tokio::test]
    async fn streams_only_requested_file_bytes() {
        let temp =
            std::env::temp_dir().join(format!("fieldnote-range-{}.wav", uuid::Uuid::new_v4()));
        fs::write(&temp, b"0123456789").unwrap();
        let mut headers = HeaderMap::new();
        headers.insert(header::RANGE, "bytes=4-6".parse().unwrap());
        let result = stream_file(&temp, &headers).await;
        assert_eq!(result.status(), StatusCode::PARTIAL_CONTENT);
        assert_eq!(result.headers()[header::CONTENT_RANGE], "bytes 4-6/10");
        assert_eq!(
            axum::body::to_bytes(result.into_body(), 10).await.unwrap(),
            &b"456"[..]
        );
        fs::remove_file(&temp).unwrap();
    }
}
