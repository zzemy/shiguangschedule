<div align="center">

# 邮课 (YouKe)

[![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20Compose%20Multiplatform-blue)](https://github.com/zzemy/youke)
[![License](https://img.shields.io/badge/License-Apache--2.0-blue)](./LICENSE)
[![NJUPT](https://img.shields.io/badge/NJUPT-%E5%8D%97%E4%BA%AC%E9%82%AE%E7%94%B5%E5%A4%A7%E5%AD%A6-orange)](https://github.com/zzemy/youke/releases)

面向**南京邮电大学（NJUPT）**学生的开源课表 / 教务 / 日程 / AI 助手应用  
独立品牌应用（包名 `top.zzemy.youke`），基于 [拾光课程表](https://github.com/ShiGuangSchedule/shiguangschedule)（Apache-2.0）二次开发

</div>

---

## ✨ 功能概览

应用包含 **5 个一级导航入口**：**课表** / **今日课表** / **AI** / **教务** / **我的**（窄屏为底部导航栏，宽屏为侧边导航栏）。

### 📅 课表与今日时间线
- **周课表与今日时间线**：周视图支持单双周与自定义周次展示；今日视图将当天课程与带时间的日程、考试、补课按起止时间统一排序，全天待办与近期考试倒计时置顶展示。
- **桌面小组件（Android）**：提供超小 2×1、紧凑 2×2、近日 4×2、竖向列表、日程列表、紧凑日程与下一节课等多种小组件。
- **智能配色与快捷调色**：新增与导入课程自动分配尽量不撞色的色盘索引；支持在课程详情底部弹窗中点选改色，也支持对整张课表一键重排颜色。
- **冲突堆叠与顺序管理**：同一时段多门课程/日程冲突时自动堆叠展示，支持在堆叠顺序面板调整显示顺序，并可直接点击对应条目进入课程或日程编辑。
- **南邮标准作息**：内置仙林与三牌楼校区标准 12 节作息时间（上午 1–5 节、下午 6–9 节、晚间 10–12 节）。

### 🏛️ 南邮正方教务（`jwglxt`）
- **教务一体查询与导入**：支持正方教务课表同步、个人考试查询、成绩与 GPA 查询、空教室筛选查询（按校区、教学楼、节次/时段与可借用状态筛选）。
- **WebVPN 校外访问与静默登录**：校外环境可通过南邮 WebVPN 登录教务；在用户显式勾选记住凭据后，Android 端支持通过隐藏 WebView 在后台静默完成 WebVPN 登录与会话续期。
- **考务双源同步与手动编辑**：支持正方个人考试查询，并保留教务处公开考务表按班级代码同步与 `.ics` 日历导入兜底；本地课程保留课程代码（`courseCode`），存在课程代码时按课程代码严格匹配个人课程。所有考试均支持在导入前与导入后手动编辑课程名、日期、时间、地点、座位号与备注。

### 🤖 AI 助手与本地兜底识别
- **AI 助手对话（`AI` Tab）**：支持校园日常问答、图片/通知截图识别，以及自然语言解析日程和课表变更（调课、停课、补课、改教室、加常规课、删课、修改或取消考试）。
- **预览勾选与手动微调**：AI 解析出的日程与课表/考试变更会生成结构化预览卡片，支持勾选部分条目及手动修改字段后再确认应用到课表或日程。
- **教务场景 AI 联动**：支持「教务 → 成绩」AI 学业分析报告，以及「空教室」自然语言意图查询（如“今天下午仙林有空教室吗”）。
- **自带接口与本地兜底**：AI 能力基于用户自行配置的 OpenAI 兼容接口（Base URL / Model / API Key）；未配置 AI、关闭 AI 或网络不可用时，仍可使用本地确定性规则兜底识别（日常日程与空教室规则解析）。

### 🔔 提醒、自动化与个性化
- **上课通知与自动模式**：支持课前通知提醒与上课自动切换勿扰 / 静音模式（已适配 Android 15+ `AutomaticZenRule` 勿扰规则与 Android 17+ 铃声模式前台服务策略）。
- **外观与备份迁移**：支持深/浅色主题、跟随系统、自定义/动态取色、课表背景图与节假日/调休设置；支持本地全量备份包导入导出、JSON/ICS 课表导入导出及 WebDAV 云备份。

---

## 📦 下载与迁移

### 获取安装包
前往 GitHub Releases 页面下载最新版：  
👉 **[https://github.com/zzemy/youke/releases](https://github.com/zzemy/youke/releases)**

Android Release APK 文件命名格式为 `youke-v<版本号>-<ABI>-release.apk`（例如 `youke-v3.0.7-arm64-v8a-release.apk`）：
- `arm64-v8a`：绝大多数现代手机（推荐）
- `armeabi-v7a`：较早的 32 位设备
- `x86_64`：模拟器或 x86 平板

### 从旧版本（拾光南邮）迁移提示
- 本应用已启用独立包名 **`top.zzemy.youke`** 与独立应用名「**邮课 / YouKe**」，不会覆盖安装旧包名应用，可直接并存安装。
- **数据迁移**：请先在旧版应用中导出本地备份包或 JSON 课表文件，再于「邮课」的「我的 → 备份与恢复 / 课表导入导出」中导入恢复。
- **权限与桌面组件**：由于应用包名独立，通知提醒、勿扰权限、后台自启动等系统权限需在新版中重新授权，桌面小组件也需重新添加。

---

## 🛠️ 本地构建与签名

项目基于 **Kotlin Multiplatform (KMP)** 与 **Jetpack Compose / Compose Multiplatform** 构建。

### 环境要求
- **JDK 21**（推荐 Eclipse Adoptium Temurin 21）
- **Android SDK**（`compileSdk = 37` / `minSdk = 26` / `targetSdk = 37`）
- **Gradle Wrapper**（仓库自带 `gradlew` / `gradlew.bat`，对应 Gradle 9.8.1）

### 常用构建与测试命令
```bash
# 运行共享模块 JVM 单元测试
./gradlew :shared:jvmTest

# 构建 Android Debug APK
./gradlew :androidApp:assembleDebug

# 构建 Android Release APK
./gradlew :androidApp:assembleRelease
```

### 签名说明
- **本地 Release 签名**：复制根目录 `key.properties.example` 为 `key.properties` 并填写本地 keystore 路径与口令（`key.properties` 与 `*.jks` / `*.keystore` 已被 `.gitignore` 忽略，请勿提交到仓库）。
- **CI 自动发布签名**：通过 GitHub Actions Secrets（`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`）在发布工作流中注入签名配置。

---

## 🔒 隐私与安全说明

- **敏感凭据本地加密保存**：
  - WebVPN 学号/密码仅在用户显式勾选记住凭据时，经 `SecureCrypto`（Android Keystore AES-GCM / JVM `keystore.p12`）加密存入独立 DataStore（`webvpn_credential.preferences_pb`）。
  - 正方教务会话与 WebVPN 会话加密存入 `jwglxt_session.preferences_pb`；AI API Key 加密存入 `api_config.preferences_pb`。
- **备份隔离规则**：
  - 应用本地导出备份仅允许 `AppSettingsModel.BACKUP_KEYS` 白名单内的通用偏好以及课表/样式数据；教务会话、WebVPN 凭据与 AI API Key **不会进入**导出备份包或 WebDAV 备份。
  - Android 自动备份规则（`backup_rules.xml`）与设备迁移规则（`data_extraction_rules.xml`）已明确排除 `api_config.preferences_pb`、`jwglxt_session.preferences_pb`、`webvpn_credential.preferences_pb` 等敏感及缓存 DataStore 文件。
- **AI 请求数据边界**：
  - 仅在用户主动触发 AI 功能时，向用户自己配置的 OpenAI 兼容端点发送必要上下文：用户输入的文本或图片、当前课表摘要（课程名/时间/地点）、近期考试摘要或只读成绩明细（课程名/学期/学分/成绩/绩点）。
  - **不会向 AI 服务发送**学号、姓名、教务密码、Cookie 或其他账号凭据；网络客户端不挂载请求头/请求体日志插件，异常信息对 API Key 做脱敏处理。

---

## 📁 目录结构

```text
.
├── androidApp/     # Android 宿主应用、桌面小组件、通知/自动模式服务与备份规则
├── shared/         # KMP 共享层（UI、ViewModel、Room 数据库、教务客户端、AI/NLP、多语言资源）
├── desktopApp/     # 桌面端入口与原生打包配置
├── iosApp/         # iOS 宿主工程目录
├── docs/           # 历史产品与技术规划文档
└── .github/        # GitHub Actions 构建、发布与版本清单同步工作流
```

---

## 📄 开源与致谢

- 本项目遵循 **[Apache-2.0](./LICENSE)** 开源协议，原项目版权归 **XingHeYuZhuan**（`Copyright (C) 2025 XingHeYuZhuan`）所有。
- 本项目基于 **[ShiGuangSchedule/shiguangschedule](https://github.com/ShiGuangSchedule/shiguangschedule)**（拾光课程表）二次开发，衷心感谢原作者及所有为原项目与教务适配仓库作出贡献的开发者。
- 本仓库（**[zzemy/youke](https://github.com/zzemy/youke)**）为独立维护的南京邮电大学定制衍生项目，除遵循 Apache-2.0 协议与开源致谢外，与原项目无任何隶属或官方关联。
