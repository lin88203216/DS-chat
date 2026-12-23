# DS Chat

基于 [DeepSeek API](https://api.deepseek.com/) 的 Android 聊天应用，提供接近网页版的对话体验，并支持联网搜索、文件与图片、会话管理和用量统计。

## 基本信息

| 项目 | 值 |
|---|---|
| 包名 | `com.ds.lite` |
| 版本 | 2.3（versionCode 14） |
| 最低 / 目标 SDK | Android 9（API 29）/ API 34 |
| 构建方式 | `aapt2` + `javac` + `d8` + `apksigner`（无 Gradle） |
| 许可证 | MIT（见 [LICENSE](LICENSE)） |

## 主要功能

- **DeepSeek 对话**：流式输出、随时停止生成、思考过程展示、推理强度与输出格式选择。
- **联网搜索**：通过 Bing / DuckDuckGo 检索并抓取网页正文（`src/com/ds/lite/Web.java`），可作为回答参考。
- **文件与图片**：选择文件/PDF/图片作为上下文；PDF 使用 `PdfRenderer` 解析，图片在应用内本地保存与展示。
- **会话管理**：新建、搜索历史会话、重命名、删除、导出对话记录。
- **用量统计**：统计 prompt / cache hit / cache miss / completion tokens，并可按自定义单价估算费用。
- **后台生成**：`KeepService` 前台服务保证切到后台不中断，通知静默、结束即撤销。
- **密钥保护**：API Key 由用户在设置中输入，经 Android Keystore + AES-GCM 加密后保存在本地，源码中不含任何密钥。

## 目录结构

```text
AndroidManifest.xml              应用清单与权限
build.sh                         打包与签名脚本
assets/ui.html                   WebView 前端界面与交互逻辑
src/com/ds/lite/
  MainActivity.java              WebView 容器、Bridge、网络请求、文件与加解密
  Web.java                       联网搜索与网页正文解析
  KeepService.java               生成期间的前台服务
res/                             图标、颜色与字符串资源
tests/                           针对 assets/ui.html 的 DOM 测试（Node.js）
```

## 构建 APK

本项目为轻量级 Android 工程，不依赖 Gradle。`build.sh` 依次执行 `aapt2 compile` → `aapt2 link` → `javac` → `d8` → 打包 `classes.dex` → `apksigner` 签名，产物为 `out/DS-Chat-v2.3.apk`。

原脚本中的路径针对手机端 shell 环境（如 Termux / AIDE 类运行环境），在其他机器上构建前请按实际情况修改以下变量：

- `JAVA_HOME`：JDK 17 路径
- `SDK`：`android-sdk` 路径，需包含 `build-tools/34.0.0` 与 `platforms/android-35/android.jar`
- `AAPT2`：`aapt2` 可执行文件路径
- 签名 keystore：默认使用 `$HOME/.android/debug.keystore`（密码 `android`）

修改后执行：

```bash
bash build.sh
```

## 运行前端测试

```bash
bash tests/run.sh
```

脚本会依次用 Node.js 运行 `tests/dom*.js`，校验 `assets/ui.html` 的 DOM 与交互逻辑（同样可按环境调整 shebang 中的 bash 路径）。

## 安装与使用

1. 从本仓库 [Releases](../../releases) 页面下载 `DS-Chat-v2.3.apk` 并安装（Android 9 及以上）。
2. 打开应用，在设置中填入自己的 DeepSeek API Key；密钥仅保存在本机，不会上传或写入仓库。
3. 可按需开启联网搜索、调整推理强度与单价设置。

## 安全提示

- 请勿将 API Key、签名 keystore 或私有配置提交到仓库。
- 联网搜索功能会向第三方搜索引擎发送查询词，请勿在查询中包含敏感信息。
