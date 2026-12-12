# 🎵 Fieldnote Music

一款面向 Android 和 Windows 的音乐播放器。用工业仪表风格的界面听本地音乐、管理在线歌单，也可以用听歌日历和音乐日记留下记录。

![Fieldnote Music](https://github.com/user-attachments/assets/160874b4-de3a-441a-b60c-a8a91069add0)

## 下载

前往 [GitHub Releases](https://github.com/Opendhuh/fieldnote-music/releases)，按平台选择安装包。

- **Android** · 下载 `.apk`，需要 Android 10 或更新版本。
- **Windows x64** · 选择以 `D` 结尾的桌面版标签（如 `v0.4.8D`），下载以 `-setup.exe` 结尾的安装包。

> 功能说明以 `main` 分支为准。安装包的功能以对应版本的发行说明为准。

## Android 版

- **MK-I 曲库主页** · 嵌入式屏幕显示当前曲目、播放状态和进度。屏幕下方有上一首、播放／暂停、下一首三个机械风格按键，点按屏幕可进入完整播放页。
- **动态 ASCII 屏幕视效** · 主页和桌搭模式共用 GPU 渲染的彩色字符画。默认使用绿色渐变底图，也可在「设置 → 配色与套装 → 屏幕视效 · ASCII」从相册选图。播放时动效更明显，暂停后轻缓流动。
- **滑动导航** · 点按底部标签或拖动发光滑块切换页面。首页可直接用 MK-I 控制播放，其他页面仍可通过底部迷你播放条操作。
- **桌搭模式与桌面小组件** · 桌搭模式显示大号时钟、实时歌词和播放进度，也可在 4×3 山脊波形小组件上控制播放。
- **本地曲库与在线歌单** · 在首页「本地」筛选中扫描手机音乐，在「音乐合集」中导入或新建歌单。支持在线音源、后台播放和播放队列。
- **外观与记录** · 支持自定义全局背景、模糊和雾面遮罩，并可在听歌日历中浏览播放记录和音乐日记。

## Windows 桌面版

![Fieldnote Music 桌面版 v0.4.8D，展示曲库、听歌日历、音乐日记、五频段山脊波形与 ASCII 桌搭](docs/images/fieldnote-desktop-v0.4.8D.png)

**v0.4.8D · Ceramic** 带来了新的桌面控制台。在「外观与播放」中选择「陶瓷白 · 声波」或「石墨黑 · 声波」，按 `Ctrl+B` 收起侧栏，给曲库留出更多空间。收起后仍能从图标栏打开歌单，下次启动时会保留侧栏状态。

### 找歌与播放

- **聚合曲库** · 一次搜索 B 站、网易云、QQ 音乐和本地曲目，也可以按音源筛选。将音频文件或文件夹拖入窗口即可添加本地音乐，支持同名 `.lrc` 歌词。
- **歌单与队列** · 从侧栏导入 B 站收藏夹、网易云或 QQ 音乐歌单。右键点击曲目可收藏、加入歌单、复制歌名或音源链接，也能手动换源。想插播一首歌，点击曲目旁的「下一首播放」即可。
- **声波进度条** · 已播放部分的声波柱会随实际采样变化，暂停时动效定格。六种进度条都支持悬停预览时间和拖动定位。

### 监听台、日历与桌搭

- **五频段山脊波形** · 点击曲库右上角的波形，展开监听台查看五个频段和同步歌词。返回控制台或切到小窗后，播放中的波形仍会持续记录。
- **听歌日历与音乐日记** · 点击全年点阵中的任意一天，查看当天听过的歌和写下的日记。在展开的监听台里，将鼠标移到喜欢的歌词上，点击「切片记入日记」。保存后就能从这一句开始回听。
- **置顶小窗与 ASCII 桌搭** · 从底部播放器打开置顶小窗，在迷你播控与桌搭之间切换。放大桌搭后，点击「沉浸」隐藏控件，保留点阵时钟和歌词。按 `Esc` 或双击画面即可退出。
- **外观与播放** · 可分别调整封面、边框、进度条和歌词底纹，也能导入壁纸。在「屏幕视效 · ASCII」中选图，调整明度、饱和度、字符精细度和动态模式，实时预览效果。

### 备份与更新

在「音源与日志」中导出 JSON 备份，保存收藏、歌单、听歌记录、日记、播放偏好、外观和自定义图片。导入时可先预览将要覆盖的内容。**备份不含登录凭证和本地音频文件。**

从 `v0.4.8D` 起，「检查更新」会单独查找以 `D` 结尾的桌面正式版。如果旧版没有提示更新，请前往 [GitHub Releases](https://github.com/Opendhuh/fieldnote-music/releases) 手动下载 Windows 安装包。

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
