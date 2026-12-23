# 函数图像 · FnPlot

> A function plotter for actually *seeing* math — type an expression, watch the curve grow.
> Roots, intersections, derivatives, definite integrals and Riemann sums included.
> Plus 3D surfaces with contour lines and space curves.
> Pure front-end, one self-contained HTML file (hand-written recursive-descent parser, no `eval`), plus a signed Android APK. Works offline.

一个用来「看」数学函数的绘图工具：输入表达式就能看到曲线，并且能求零点、交点、导数、定积分、矩形和；切换到 3D 还能画曲面、等高线和空间曲线。
纯前端实现，单个 HTML 文件自包含（自研递归下降表达式解析，不使用 `eval`），同时自带 Android 安装包，支持离线使用。

<p align="center">
  <img src="images/desktop.png" width="820" alt="桌面端">
  <img src="images/mobile.png" width="220" alt="手机端">
</p>

三维曲面 + 等高线 + 空间曲线：

<p align="center">
  <img src="images/3d.png" width="820" alt="三维曲面">
  <img src="images/3d-mobile.png" width="220" alt="手机端三维">
</p>

## 功能

- **二维 / 三维切换**：侧栏顶部一键切「2D 曲线 / 3D 曲面」，两套视图各自记住视角与设置
- **三维曲面**：输入 `z = f(x, y)`（如 `sin(x)*cos(y)`、`sqrt(16-x^2-y^2)`），带山体式光照、可多面叠加并正确互相遮挡，拖动旋转、双指/滚轮缩放、惯性滑动、自动旋转
- **等高线**：曲面按自身起伏自动分 8 级，画出地形图式的等值线，和曲面一起参与深度排序
- **空间曲线**：写 `x(t), y(t), z(t)` 三段（如 `2cos(t), 2sin(t), t*0.6`），t 范围可调，曲线会被曲面正确遮挡
- **多函数叠加**：任意条表达式同时绘制，自动配色，可逐条显示/隐藏/删除
- **表达式解析**：支持 `+ - * / ^`、括号、隐式乘法（`2x`、`3sin(x)`）、`pi`/`e`、常用函数（`sin cos tan asin acos atan sinh cosh tanh log ln log2 sqrt abs exp floor ceil sign min max pow`）
- **视图操作**：拖拽平移、滚轮/双指缩放、双击复位、缩放按钮平滑过渡
- **求零点与交点**：扫符号变化 + 二分细化，交点精确到 1e-10，结果可点击直接定位
- **导数**：一键叠加导函数虚线，中心差分求值；悬停显示切线并给出该点斜率
- **定积分**：可拖动的 `a`/`b` 圆形手柄，复合 Simpson（1200 段）计算，阴影填充
- **矩形和**：中点黎曼和，分割数 `n = 0…80` 可调，直观演示「和 → 积分」
- **特征点**：自动标注极值点与拐点
- **绘制动画**：曲线从左往右生长（1150ms），`▶` 可重播，交互即打断
- **三套主题**：深色 / 浅色 / 护眼，切换时画布交叉溶解过渡
- **Apple 风格动效**：弹簧曲线按钮回弹、条目入场、面板弹出、数值跳动、视图缓动，并遵守 `prefers-reduced-motion`
- **手机适配**：≤760px 侧栏变成底部抽屉（半屏 / 展开两档，上滑展开、下滑收起），工具栏变底部浮动胶囊，适配安全区；回车确认表达式并收起键盘；iOS 长按保存图片
- **可安装到桌面**：带 `manifest.webmanifest` 与图标，支持 PWA 独立窗口运行
- **保存到相册**：APK 里点 `⤓` 会通过原生桥把截图直接写进系统相册 `Pictures/FnPlot`（WebView 不支持 `<a download>`）
- **自动更新**：启动后静默检查 GitHub 最新 Release（一天一次），有新版就在 App 内下载并调起安装器；侧栏底部也有手动「检查更新」`
- **离线可用**：Service Worker 缓存（页面走「网络优先」保证能更新，断网自动回退缓存），断网时右上角出现橙色提示

## 两种用法

### 1. 直接用网页（电脑 / iPad / 手机）

打开 `index.html` 即可；部署到静态托管后，iOS Safari「分享 → 添加到主屏幕」、Android Chrome「添加到主屏幕」，就能像 App 一样全屏使用。

### 2. 安装 Android APK

`dist/fnplot-1.3.apk`（约 414 KB，`minSdk 21`，`targetSdk 34`，包名 `com.cc.fnplot`）。
传到手机后点击安装，需要允许「安装未知来源应用」。这是一个 WebView 外壳，界面与网页版完全一致，离线可用。

**按原生 App 习惯做的细节**：状态栏 / 导航栏配色跟随主题（浅色主题自动换成深色图标）；返回键先收起面板与浮层，再退出；自适应图标（Android 8+ 不再是默认白底方块）；启动窗口预设深色，冷启动不闪白；关掉网页长按选中、点击蓝框、滚动到头的光晕；输入法回车确认表达式并收起键盘。

> 自签名安装包，未上架任何应用商店。后续版本必须用同一密钥签名才能覆盖安装，`android/fnplot.keystore` 请备份好（密码 `fnplot2026`）。

## 自己构建 APK

`android/` 是一个**不依赖 Gradle** 的最小工程，用 `aapt2 + javac/ecj + d8 + zipalign + apksigner` 手工打包，适合不想装 Android Studio 的场景。

需要：JDK（含 `javac`，或用 `ecj.jar`）、Android `build-tools`（34 及以上）、`platforms/android-35/android.jar`。

```bash
cd android
SDK=/path/to/sdk BT=$SDK/build-tools/34.0.0 AJ=$SDK/platforms/android-35/android.jar ./build.sh
```

脚本会：编译资源 → 链接（含 `assets/`）→ 编译 Java → 生成 DEX → 组装对齐 → 首次自动生成密钥库 → 签名并校验。
首次构建会生成 `build/fnplot.keystore`，**请自己保管并备份**，后续升级必须用同一密钥签名，否则无法覆盖安装。

修改界面只需要改 `assets/index.html`（就是根目录 `index.html` 的副本），重新跑一次脚本即可。

## 自动发布与自动更新

`.github/workflows/build-apk.yml` 会在推送 `v*` 标签（或手动触发）时，用同一份签名密钥构建 APK 并挂到 Release。App 里的「检查更新」读的就是 `releases/latest`，所以流程是：

1. 改代码 → 把 `AndroidManifest.xml` 里的 `versionName` / `versionCode` 加一（`versionCode` 必须递增，否则装不上）
2. 提交并推一个标签：`git tag v1.4 && git push origin v1.4`
3. 云端构建完自动出现在 Releases，用户打开 App 就会收到更新提示

首次需要配置一个仓库 Secret：`KEYSTORE_B64`，内容是 `android/fnplot.keystore` 的 base64：

```bash
base64 -w0 android/fnplot.keystore   # 把输出整段粘到 Settings → Secrets → Actions
```

（Windows PowerShell 用 `[Convert]::ToBase64String([IO.File]::ReadAllBytes("android\fnplot.keystore"))`）

第一次收到更新提示时，系统会要求允许「函数图像」安装未知应用，允许一次即可，之后自动生效。

## 目录

```
index.html              # 全部代码：UI + 解析器 + 渲染 + 交互（单文件）
icon.png                # 应用图标 512×512
manifest.webmanifest    # PWA 配置
sw.js                   # 离线缓存（Service Worker）
android/                # 安卓外壳工程（WebView + 手工构建脚本）
dist/fnplot-1.3.apk     # 已签名安装包（最新）
```

## 技术要点

- 表达式解析：手写词法 + 递归下降（`expr → term → unary → power → primary`），支持右结合幂与隐式乘法，AST 缓存编译结果，避免每次求值重复解析
- 绘图：Canvas 2D，逐像素列采样，处理渐近线断点（跳跃过大即断笔）与定义域外（`NaN`/`Infinity`）
- 积分：复合 Simpson；矩形和：中点法
- 零/交点：区间扫描符号变化 + 二分
- 三维：正交投影 + 画家算法。全部面片、等高线段、曲线段进同一个数组按深度排序后绘制，因此多层曲面与曲线之间能正确互遮；面片颜色用中心差分求坡度做明暗（假光照），z 轴按数据上下界建立方框、起伏过大时等比例压缩，避免曲面被裁成「一堵墙」
- 状态：`localStorage`（key `fnplot.v2`）保存主题、函数列表、视图与 3D 视角

## License

MIT