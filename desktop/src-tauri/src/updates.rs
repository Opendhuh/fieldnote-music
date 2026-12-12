use super::{AppState, UA};
use serde::{Deserialize, Serialize};
use tauri::{AppHandle, State};

const RELEASES: &str = "https://api.github.com/repos/Opendhuh/fieldnote-music/releases";
const PAGE_SIZE: usize = 100;

#[derive(Deserialize)]
#[cfg_attr(test, derive(Clone))]
struct Asset {
    name: String,
    browser_download_url: String,
}

#[derive(Deserialize)]
#[cfg_attr(test, derive(Clone))]
struct Release {
    tag_name: String,
    draft: bool,
    prerelease: bool,
    body: Option<String>,
    assets: Vec<Asset>,
}

#[derive(Serialize)]
pub struct UpdateInfo {
    latest_version: String,
    has_update: bool,
    release_notes: String,
    download_url: String,
    direct_download: bool,
}

type Version = [u32; 3];

fn version(input: &str) -> Option<Version> {
    let mut parts = input.split('.');
    let mut numbers = [0; 3];
    for number in &mut numbers {
        let part = parts.next()?;
        if !part.bytes().all(|byte| byte.is_ascii_digit()) {
            return None;
        }
        *number = part.parse().ok()?;
    }
    parts.next().is_none().then_some(numbers)
}

fn desktop_version(release: &Release) -> Option<Version> {
    if release.draft || release.prerelease {
        return None;
    }
    version(release.tag_name.strip_prefix('v')?.strip_suffix('D')?)
}

fn latest_desktop(releases: Vec<Release>) -> Option<(Version, Release)> {
    releases
        .into_iter()
        .filter_map(|release| Some((desktop_version(&release)?, release)))
        .max_by_key(|(number, _)| *number)
}

fn update_info(current: Version, (latest, release): (Version, Release)) -> UpdateInfo {
    let tag = release.tag_name;
    let number = tag.trim_start_matches('v').trim_end_matches('D');
    let suffix = format!("_{number}_x64-setup.exe");
    let download_prefix =
        format!("https://github.com/Opendhuh/fieldnote-music/releases/download/{tag}/");
    let installer = release.assets.into_iter().find(|asset| {
        asset.name.to_ascii_lowercase().ends_with(&suffix)
            && asset.browser_download_url.starts_with(&download_prefix)
    });
    let direct_download = installer.is_some();
    let download_url = installer
        .map(|asset| asset.browser_download_url)
        .unwrap_or_else(|| {
            format!("https://github.com/Opendhuh/fieldnote-music/releases/tag/{tag}")
        });
    UpdateInfo {
        latest_version: tag,
        has_update: latest > current,
        release_notes: release.body.unwrap_or_default(),
        download_url,
        direct_download,
    }
}

#[tauri::command]
pub async fn check_app_update(
    app: AppHandle,
    state: State<'_, AppState>,
) -> Result<UpdateInfo, String> {
    let current = app.package_info().version.to_string();
    let installed = version(&current).ok_or("无法识别本机桌面版版本号")?;
    state.log(
        &app,
        "INFO",
        "UPDATE",
        format!("检查桌面版更新 (v{current})"),
    );
    let info = update_info(installed, fetch_latest(&state.client).await?);
    state.log(
        &app,
        "INFO",
        "UPDATE",
        format!("最新桌面正式版 {}", info.latest_version),
    );
    Ok(info)
}

async fn fetch_latest(client: &reqwest::Client) -> Result<(Version, Release), String> {
    let mut best = None;
    for page in 1u32.. {
        let response = client
            .get(RELEASES)
            .query(&[("per_page", PAGE_SIZE), ("page", page as usize)])
            .header("User-Agent", UA)
            .header("Accept", "application/vnd.github+json")
            .send()
            .await
            .map_err(|_| "网络连接失败，请检查网络后重试")?;
        let status = response.status();
        if status.as_u16() == 429
            || (status.as_u16() == 403
                && response
                    .headers()
                    .get("x-ratelimit-remaining")
                    .is_some_and(|v| v == "0"))
        {
            return Err("GitHub 暂时限制了检查次数，请稍后重试或直接查看发布页".into());
        }
        if !status.is_success() {
            return Err(format!("GitHub 检查更新失败（HTTP {status}）"));
        }
        let releases: Vec<Release> = response.json().await.map_err(|error| {
            if error.is_decode() {
                "GitHub 发布信息格式异常"
            } else {
                "网络中断，请重试"
            }
        })?;
        let last = releases.len() < PAGE_SIZE;
        if let Some(candidate) = latest_desktop(releases) {
            if best
                .as_ref()
                .is_none_or(|(number, _)| candidate.0 > *number)
            {
                best = Some(candidate);
            }
        }
        if last {
            break;
        }
    }
    best.ok_or_else(|| "暂未找到已发布的桌面正式版".into())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    #[ignore = "requires access to the public GitHub Releases API"]
    async fn live_desktop_release() {
        let client = reqwest::Client::builder()
            .connect_timeout(std::time::Duration::from_secs(10))
            .read_timeout(std::time::Duration::from_secs(20))
            .build()
            .unwrap();
        let latest = fetch_latest(&client).await.unwrap();
        let installed = version(env!("CARGO_PKG_VERSION")).unwrap();
        let older = update_info([0, 4, 5], latest.clone());
        let expected = latest.0;
        let info = update_info(installed, latest);
        println!(
            "Installed {installed:?}, latest {}, update {}, from 0.4.5 {}, link {}",
            info.latest_version, info.has_update, older.has_update, info.download_url
        );
        assert_eq!(info.has_update, expected > installed);
        assert!(older.has_update);
        assert_eq!(older.download_url, info.download_url);
        assert!(
            info.direct_download,
            "No Windows x64 installer for {}",
            info.latest_version
        );
    }

    fn release(tag: &str) -> Release {
        Release {
            tag_name: tag.into(),
            draft: false,
            prerelease: false,
            body: None,
            assets: vec![],
        }
    }

    #[test]
    fn compares_all_three_numeric_parts() {
        assert!(version("0.4.10").unwrap() > version("0.4.9").unwrap());
        assert!(version("0.5.0").unwrap() > version("0.4.99").unwrap());
        for tag in [
            "v0.7.0",
            "0.4.8D",
            "v0.4D",
            "v0.4.8-betaD",
            "v0.4.1.2D",
            "v0..8D",
        ] {
            assert_eq!(desktop_version(&release(tag)), None);
        }
    }

    #[test]
    fn picks_highest_stable_desktop_release_regardless_of_order() {
        let mut draft = release("v1.0.0D");
        draft.draft = true;
        let mut beta = release("v0.5.0D");
        beta.prerelease = true;
        let selected = latest_desktop(vec![
            release("v0.7.1"),
            draft,
            release("v0.4.10D"),
            beta,
            release("v0.4.9D"),
        ])
        .unwrap();
        assert_eq!(selected.0, [0, 4, 10]);
        let info = update_info([0, 4, 10], selected);
        assert!(!info.has_update && !info.direct_download);
        assert!(info.download_url.ends_with("/tag/v0.4.10D"));
        assert!(latest_desktop(vec![release("v1.2.3")]).is_none());
    }

    #[test]
    fn matches_the_tag_and_windows_architecture() {
        let mut item = release("v0.4.8D");
        for name in [
            "unrelated.exe",
            "Music_0.4.8_arm64-setup.exe",
            "Music_0.4.7_x64-setup.exe",
            "Fieldnote.Music_0.4.8_x64-setup.exe",
        ] {
            item.assets.push(Asset {
                name: name.into(),
                browser_download_url: format!(
                    "https://github.com/Opendhuh/fieldnote-music/releases/download/v0.4.8D/{name}"
                ),
            });
        }
        let info = update_info([0, 4, 7], latest_desktop(vec![item]).unwrap());
        assert!(info.has_update && info.direct_download);
        assert!(info
            .download_url
            .ends_with("/Fieldnote.Music_0.4.8_x64-setup.exe"));
    }
}
