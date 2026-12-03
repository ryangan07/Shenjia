# 身价 · Worth

A tiny app that shows, in real time, how much you have earned during your shift. Supports English and Chinese (auto-detected, switchable in Details).

**Android (APK):** <https://github.com/ryangan07/shenjia/releases/latest/download/Shenjia.apk>

**iPhone / web:** <https://ryangan07.github.io/shenjia/> — open in Safari → Share → Add to Home Screen

---

上班时实时看到自己赚了多少的小工具。按排班和时薪，用翻页卡片实时显示今天已赚的金额。

## 下载 APK

最新版：<https://github.com/ryangan07/shenjia/releases/latest/download/Shenjia.apk>

每次推送到 `main`，GitHub Actions 会自动打包一个新的 APK 并发布到 Releases。新版签名不变，可以直接覆盖安装，资料会保留。

## 结构

- `app/src/main/assets/www/` — 网页本体（`index.html`），也可以直接部署到 Netlify
- `app/src/main/java/.../MainActivity.java` — 用 WebView 装载网页的 Android 外壳
- `.github/workflows/build-apk.yml` — 自动打包 APK
