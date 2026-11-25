# 🎵 Fieldnote Music

一款面向 Android 和 Windows 的音乐播放器。用工业仪表风格的界面听本地音乐、管理在线歌单，也可以用听歌日历和音乐日记留下记录。

![Fieldnote Music](https://github.com/user-attachments/assets/160874b4-de3a-441a-b60c-a8a91069add0)

## 下载

前往 [GitHub Releases](https://github.com/Opendhuh/fieldnote-music/releases)，按平台选择安装包。

- **Android** · 下载 `.apk`，需要 Android 10 或更新版本。
- **Windows x64** · 选择以 `D` 结尾的桌面版标签（如 `v0.4.5D`），下载以 `-setup.exe` 结尾的安装包。

> 功能说明以 `main` 分支为准。安装包的功能以对应版本的发行说明为准。

## Android 版

- **MK-I 曲库主页** · 嵌入式屏幕显示当前曲目、播放状态和进度。屏幕下方有上一首、播放／暂停、下一首三个机械风格按键，点按屏幕可进入完整播放页。
- **动态 ASCII 屏幕视效** · 主页和桌搭模式共用 GPU 渲染的彩色字符画。默认使用绿色渐变底图，也可在「设置 → 配色与套装 → 屏幕视效 · ASCII」从相册选图。播放时动效更明显，暂停后轻缓流动。
- **滑动导航** · 点按底部标签或拖动发光滑块切换页面。首页可直接用 MK-I 控制播放，其他页面仍可通过底部迷你播放条操作。
- **桌搭模式与桌面小组件** · 桌搭模式显示大号时钟、实时歌词和播放进度，也可在 4×3 山脊波形小组件上控制播放。
- **本地曲库与在线歌单** · 在首页「本地」筛选中扫描手机音乐，在「音乐合集」中导入或新建歌单。支持在线音源、后台播放和播放队列。
- **外观与记录** · 支持自定义全局背景、模糊和雾面遮罩，并可在听歌日历中浏览播放记录和音乐日记。

## Windows 桌面版

![Fieldnote Music Windows 桌面版预览](https://github.com/user-attachments/assets/ed4dc36d-0b2f-4e84-aa88-469f8ae46ad9)

- **本地曲库与在线歌单** · 从「本地」筛选添加文件或文件夹，也可以直接拖入，支持同名 `.lrc` 歌词。侧栏可新建歌单，或导入 B 站收藏夹、网易云和 QQ 音乐歌单。
- **播放队列与置顶小窗** · 可指定下一首、从托盘切歌。打开底部置顶小窗后，可在「迷你播控」和「桌搭」之间切换，播放进度继续保留。
- **五频段山脊波形** · 曲库右侧实时预览，点开可看完整波形。返回控制台、切换小窗或放大桌搭时，播放中的波形会继续记录。
- **动态 ASCII 与桌搭模式** · 桌搭可放大到主窗口尺寸，也能缩回小窗，ASCII 画面铺满应用内容区。时钟与进度时间使用 5×7 点阵数字。在「外观与播放 → 屏幕视效 · ASCII」可选图、实时预览、切换四套预设，并调整明度、饱和度、动态幅度、字符精细度和底色透出。动效支持跟随播放、静止和环境微动。
- **滑动导航与日记预览** · 左栏发光滑块跟随当前页面。听歌日历可打开日记全文，查看关联歌曲、回听歌词切片或进入编辑。
- **外观自定义** · 一键切换「冰川实验室」「深空天文台」「复古示波器」，也可以单独调整封面、边框、进度条和歌词底纹，或导入自己的背景图。

## 本地开发

### Windows · React、TypeScript、Tauri

准备 Node.js、Rust MSVC 工具链、Visual Studio C++ 构建工具和 WebView2 后，从仓库根目录执行以下命令。

```powershell
cd desktop
npm ci
npm run tauri dev
```

在 `desktop/` 中运行 `npm run tauri build -- --bundles nsis` 生成 Windows `.exe` 安装包。

### Android · Kotlin、Jetpack Compose、Media3

用 Android Studio 打开仓库根目录，配置 JDK 17 和 Android SDK 35。当前 Debug 构建需要 `app/fieldnote-debug.keystore`。配置好签名后，可运行 `app` 模块，或在仓库根目录执行 `gradle assembleDebug`。

## Contributors

- Opendhuh（20％）
- Gemini (AI Collaborator)（80％）
- GPT (AI Collaborator)（DESKTOP 80％）
