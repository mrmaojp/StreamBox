# TVBoxMobile

基于
* [q215613905](https://github.com/q215613905)/[TVBoxOS](https://github.com/q215613905/TVBoxOS)   

## Build

### GitHub Actions（推荐）
推到 `main` 分支或手动触发 `Build APK` 工作流。每次构建成功后：
- 自动发布到 [Releases · latest](https://github.com/mrmaojp/StreamBox/releases/tag/latest)（免登录直接下载 APK）
- 同时在本次运行页面的 Artifacts 里保留 `StreamBox-apk`

### 本地构建
需要 **JDK 17**（AGP 7.2.2 / Gradle 7.3.3 不支持 JDK 18 及以上）和 Android SDK（compileSdk 33，会自动下载缺的组件）。

先补齐 DLNA 投屏库——`com.github.devin1014.DLNA-Cast:dlna-dmc:V1.0.0` 在 jitpack 上已无法构建（它的发布脚本依赖已停服的 jcenter/bintray），所以改为把源码当子模块编译：

```
git clone --depth 1 --branch V1.0.0 https://github.com/devin1014/DLNA-Cast.git dlna-cast
: > dlna-cast/jcenter.gradle            # PowerShell: Clear-Content dlna-cast\jcenter.gradle
./gradlew assembleRelease
```

产物：`app/build/outputs/apk/release/MBox_v1.1.1_release_<日期>.apk`

### 签名
仓库里保存的是 `.signing/TVBoxOSC.jks.b64`（keystore 的 base64 文本），Actions 构建前会解码成根目录的 `TVBoxOSC.jks`，alias、storePassword、keyPassword 均为 `TVBoxOSC`，保证每次构建签名一致、可直接覆盖安装。
本地构建时把 `TVBoxOSC.jks` 放到仓库根目录即可（该文件被 `.gitignore` 忽略）。
想换成自己的签名，在仓库根目录新建 `keystore.properties`（该文件不会被提交）：

```
storeFile=your.jks
storePassword=xxxx
keyAlias=xxxx
keyPassword=xxxx
```

原版 MBox 的构建记录：[Github Actions](https://github.com/XiaoRanLiu3119/MBox-Build/actions)   

精力有限,未必会及时维护,仅用于学习
   
## 推荐使用   
[takagen99](https://github.com/takagen99/Box)   
[FongMi](https://github.com/FongMi/TV)  
