# 🎵 Fieldnote Music

一款面向 Android 和 Windows 的音乐播放器。用工业仪表风格的界面听本地音乐、管理在线歌单，也可以用听歌日历和音乐日记留下记录。

![Fieldnote Music](https://github.com/user-attachments/assets/160874b4-de3a-441a-b60c-a8a91069add0)

## 下载

前往 [GitHub Releases](https://github.com/Opendhuh/fieldnote-music/releases)，按平台选择安装包。

- **Android** · 下载 `.apk`，需要 Android 10 或更新版本。
- **Windows x64** · 下载以 `-setup.exe` 结尾的安装包。

## Windows 桌面版

![Fieldnote Music Windows 桌面版预览](https://github.com/user-attachments/assets/ed4dc36d-0b2f-4e84-aa88-469f8ae46ad9)

- **本地曲库与在线歌单** · 拖入音频文件或文件夹即可加入曲库，支持同名 `.lrc` 歌词。可导入 B 站收藏夹、网易云和 QQ 音乐歌单。
- **播放队列与迷你歌词** · 可指定下一首、从托盘切歌，或用置顶迷你播放器查看当前句和下一句歌词。
- **五频段山脊波形** · 全屏播放页展示实时频谱。播放期间返回控制台或切换到迷你播放器，波形会继续记录。
- **外观自定义** · 一键切换「冰川实验室」「深空天文台」「复古示波器」，也可以单独调整封面、边框、进度条和歌词底纹，或导入自己的背景图。

## Android 版

- **随身播放** · 扫描本地音乐，支持在线音源、后台播放和播放队列。
- **桌面小组件与桌搭模式** · 用 4×3 山脊波形小组件控制播放，也可以打开桌搭模式查看歌词和进度。
- **外观与记录** · 支持全局背景、模糊和雾面遮罩，并可在听歌日历中浏览播放记录和音乐日记。

## 本地开发

### Windows · React、TypeScript、Tauri

准备 Node.js、Rust MSVC 工具链、Visual Studio C++ 构建工具和 WebView2 后，从仓库根目录运行：

```powershell
cd desktop
npm ci
npm run tauri dev
```

在 `desktop/` 中运行 `npm run tauri build` 生成安装包。

### Android · Kotlin、Jetpack Compose、Media3

用 Android Studio 打开仓库根目录，配置 JDK 17 和 Android SDK 35。当前 Debug 构建需要 `app/fieldnote-debug.keystore`。配置好签名后，可运行 `app` 模块，或在仓库根目录执行 `gradle assembleDebug`。

## Contributors

- Opendhuh（20％）
- Gemini (AI Collaborator)（80％）
- GPT (AI Collaborator)（DESKTOP 80％）
