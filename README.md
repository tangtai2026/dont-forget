# Dont Forget

基于情境感知的核对清单应用（Android）。应用在用户完成一个动作、即将进入下一个动作的时刻呈现检查清单，例如起床、出门、到公司、下班、回家和睡前。

需求见 [技术规格文档](docs/spec.md)，各张票在 GitHub issue 中（标签 `ticket`）。

## 开发

- 环境要求：JDK 21、Android SDK（compileSdk 37）。
- 构建：`gradlew assembleDebug`，安装包在 `app/build/outputs/apk/debug/`。
- 单元测试：`gradlew testDebugUnitTest`，判断规则都在 `app/src/test` 中回放验证。
- 设备端测试：连接设备后运行 `gradlew connectedDebugAndroidTest`，检查数据库结构和读写。

## 目录结构

```
app/src/main/java/dev/karasawaumi/dontforget
├── data        本地数据库（Room）：设置、清单、提醒记录、判断记录、地点
├── logic       信号接收和判断规则；规则是不依赖 Android 的纯函数，可以直接写单元测试
├── delivery    提醒的发出、延迟投递和通知
├── checklist   八个内置情境和默认清单
└── ui          首页、清单页、判断记录页、设置页
```

`app/schemas` 保存每一版的数据库结构，设备端测试用它检查升级脚本。修改数据表后要同时写升级脚本。

## 验收

`.trae/skills/device-verify` 中的脚本可以在模拟器或真机上操作应用、模拟信号并截图留证，用法见其中的 `SKILL.md`。

## 正式版

`gradlew assembleRelease` 生成正式版安装包。签名之前在项目根目录新建 `keystore.properties`，内容如下，这个文件不提交到 Git：

```
storeFile=密钥库文件的路径
storePassword=密钥库密码
keyAlias=密钥别名
keyPassword=密钥密码
```

## 已知限制

- 身体活动识别和地理围栏依赖 Google Play 服务。设备上没有它时，睡前清单改为在准备睡觉时间提醒，位置判断改为依靠 WiFi 和低频率的位置更新。
- 延迟投递等待期间应用进程被结束的话，待发的通知不会补发。
- 应用进程需要一直运行才能收到解锁和熄屏，请勿把应用加入系统的省电限制。
