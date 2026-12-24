> 历史规划文档，部分内容已过时，以 [README.md](../README.md) 为准。

# shiguangschedule 南邮教务系统集成产品与技术规划

## 核心结论（TL;DR）

1. **信息架构**：**不增加第 5 个底栏**。保留现有 4 项主导航，将现有底栏「考试（`ExamCenter`）」升级为「**教务**」聚合中心，内部使用顶部 Tab（`考试 / 成绩 / 课表 / 空教室`），校历与等级考试作为入口卡片收敛在「教务」内或「课表/成绩」页顶部。
2. **会话与安全**：把 `JwglxtClient` 抽离为多模块共享会话层；`JSESSIONID` 经 `SecureCrypto` 加密存 DataStore，**「记住密码」默认关闭**（关闭时密码永不落盘，仅在内存中完成当次 RSA 登录）。
3. **实施节奏**：先落「**会话持久化 + 教务 Tab 容器**」（最快消除重复登录痛点），再上线「**成绩与 GPA**」（最高频刚需），随后做「**课表对比同步**」与「**空教室**」，最后补「等级考试 / 校历」。
4. **严格边界**：**不做任何写操作自动化**（选课、退课、评教），不接入 StuDev；无服务端轮询，仅 App 内前台按需静默检查与 Diff 提示；考试模块保留公开表 `NjuptJwcExamClient` 兜底。

---

## 0. 现状核验（基于代码实读）

### 已验证事实
- **导航结构**：[Navigation.kt](file:///D:/Folders/demo/shiguangschedule/shared/src/commonMain/kotlin/com/xingheyuzhuan/shiguangschedule/Navigation.kt) 定义 4 个一级页面：`TodaySchedule`、`CourseSchedule`、`ExamCenter`、`Settings`；[NavigationComponents.kt](file:///D:/Folders/demo/shiguangschedule/shared/src/commonMain/kotlin/com/xingheyuzhuan/shiguangschedule/ui/components/NavigationComponents.kt) 使用 `FixedWidthNavBarContainer` 渲染 4 项浮动胶囊底栏（窄屏）与 `NavigationRail`（宽屏）。
- **考试中心与双源**：[ExamCenterScreen.kt](file:///D:/Folders/demo/shiguangschedule/shared/src/commonMain/kotlin/com/xingheyuzhuan/shiguangschedule/ui/exam/ExamCenterScreen.kt) 与 [ExamCenterViewModel.kt](file:///D:/Folders/demo/shiguangschedule/shared/src/commonMain/kotlin/com/xingheyuzhuan/shiguangschedule/ui/exam/ExamCenterViewModel.kt) 已实现双源切换（正方个人考试优先，公开表 `NjuptJwcExamClient` 兜底）、6 小时检查节流、快照 `computeExamDiff` 对比、`ExamMatcher` 课表匹配及 `ScheduleEvent` 去重导入。
- **正方客户端能力**：[JwglxtClient.kt](file:///D:/Folders/demo/shiguangschedule/shared/src/commonMain/kotlin/com/xingheyuzhuan/shiguangschedule/data/api/exam/JwglxtClient.kt) 已实现 `http://jwglxt.njupt.edu.cn` RSA 登录（`/xtgl/login_slogin.html` + `/xtgl/login_getPublicKey.html`）及个人考试查询（`/kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105`），并在 [JwglxtParseTempTest.kt](file:///D:/Folders/demo/shiguangschedule/shared/src/jvmTest/kotlin/com/xingheyuzhuan/shiguangschedule/data/api/exam/JwglxtParseTempTest.kt) 验证 JSON 字段映射；但当前 `cookieStore` 与 `loggedIn` 仅存于内存。
- **存储与加密基础**：[AppSettingsRepository.kt](file:///D:/Folders/demo/shiguangschedule/shared/src/commonMain/kotlin/com/xingheyuzhuan/shiguangschedule/data/repository/AppSettingsRepository.kt) 使用 DataStore 并通过 `BACKUP_KEYS` 白名单控制备份范围；[SecureCrypto.kt](file:///D:/Folders/demo/shiguangschedule/shared/src/commonMain/kotlin/com/xingheyuzhuan/shiguangschedule/tool/SecureCrypto.kt) 在 `androidMain` 基于 Android Keystore AES-GCM 实现，在 `jvmMain` 基于 `filesDir/keystore.p12` 实现，**`iosMain` 尚无 `SecureCrypto` actual 实现**；[MainAppDatabase.kt](file:///D:/Folders/demo/shiguangschedule/shared/src/commonMain/kotlin/com/xingheyuzhuan/shiguangschedule/data/db/main/MainAppDatabase.kt) 当前为 Room3 `version = 9`（支持 `AutoMigration`）；[SharedModule.kt](file:///D:/Folders/demo/shiguangschedule/shared/src/commonMain/kotlin/com/xingheyuzhuan/shiguangschedule/data/di/SharedModule.kt) 采用 Koin `@Single` / `@KoinViewModel` 注解扫描。

### 待验证假设（开发前需实机/校园网抓包确认）
- 正方 V9 各功能菜单的 `gnmkdm` 编号、精确 URL 路径及返回 JSON 字段名。
- `JSESSIONID` 在不活跃状态下的服务端真实过期时长，以及连续输错或异地触发图形验证码的阈值。
- 校园网外（含南邮 WebVPN）对 `http://jwglxt.njupt.edu.cn` 的可达性与重定向行为。

---

## 1. 功能范围与优先级

| 模块 | 优先级 | 用户价值 | 实现成本 | 正方 V9 常见端点（均标注待实机核验，考试除外） | 主要风险 |
| --- | --- | --- | --- | --- | --- |
| **考试安排** | 已完成 | 高（考场/座位准确） | — | `/kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105`（已验证） | 公开表无班级列时需靠课表兜底 |
| **成绩查询** | **P0** | 极高（出分刚需） | 中 | `/cjcx/cjcx_cxDgXscj.html?doType=query&gnmkdm=N305005`（待核验） | 评教未完成拦截、成绩明细字段差异 |
| **学分 / 绩点** | **P0** | 高（学业进度概览） | 小–中 | 同成绩接口字段（`jd`/`xf`）+ 培养方案/学业预警页 HTML/JSON（待核验） | 校内 GPA 口径（含补考/任选）与前端计算偏差 |
| **课表查询与对比** | **P1** | 高（补齐选课/调停课差异） | 中–大 | `/kbcx/xskbcx_cxXsgrkb.html?gnmkdm=N2151`（待核验） | 实践课/单双周/合班节次解析复杂，易误覆盖本地微调 |
| **空教室查询** | **P1** | 中高（日常自习刚需） | 中 | `/cdjy/cdjy_cxKxcdlb.html?doType=query&gnmkdm=N2155`（待核验） | 节次位掩码（`zcd`/`jcd`）与教学楼字典映射需抓包 |
| **等级考试成绩** | **P2** | 中（四六级/计算机查分） | 小 | `/kwgl/djksbm_cxDjkscjIndex.html` 或 `/cjcx/djkscj_...`（待核验） | 学院/校区历史数据缺失或字段为空 |
| **校历查询** | **P2** | 低–中（核对开学日/考试周） | 小 | `/xtgl/index_cxAreaFive.html` 或教务处公开页校历（待核验） | 页面多为 HTML/图片，结构易微调 |

---

## 2. 信息架构与导航决策

### 方案对比与推荐
- **方案 A（推荐）：将现有「考试」一级页升级为「教务」一级页 + 内部二级 Tab**。
- **方案 B（不推荐）：保留「考试」，新增第 5 个「教务」一级底栏**。

### 决策理由（贴合 `NavigationComponents.kt` 现有约束）
1. `FixedWidthNavBarContainer` 会按「1 个展开态 + 3 个折叠态」预计算浮动胶囊总宽度。若扩至 5 项，在 360dp 窄屏下胶囊极易贴边甚至挤压边距，破坏现有胶囊动效与留白。
2. 考试本身属于教务服务子集，合并后「今日 / 课表 / 教务 / 设置」4 项语义更均衡，宽屏 `NavigationRail` 亦无需调整布局密度。
3. **内部结构**：顶部栏标题由「考试」改为「教务」（保留 `Destination.ExamCenter` 或新增别名兼容既有序列化），下方放置可滑动 `SecondaryTabRow`：`考试` | `成绩` | `课表` | `空教室`；「等级考试」收纳于「成绩」页顶部入口或胶囊切换，「校历」收纳于教务右上角/「课表」Tab 顶部提示卡（可联动设置当前课表 `semesterStartDate`）。

---

## 3. 登录与会话架构

### 3.1 共享会话与客户端拆分
- 将 `JwglxtClient` 从 `data/api/exam/` 上移或拆分为 `data/api/jwglxt/`：
  - `JwglxtSessionClient`（`@Single`）：持有 `HttpClient`、`Mutex`、Cookie 容器、RSA 登录、统一响应拦截与失效判定。
  - 业务 API 适配器：`JwglxtExamApi`、`JwglxtGradeApi`、`JwglxtScheduleApi`、`JwglxtRoomApi`，共享同一 `JwglxtSessionClient`。

### 3.2 会话持久化与「记住密码」策略
- **独立存储**：在 `DataStoreModule.kt` 新增 `@Named("JwglxtSession")` DataStore（独立文件 `jwglxt_session.preferences_pb`），**严禁**将账号/Cookie/密码写入 `AppSettingsModel.BACKUP_KEYS`，防止导出的备份文件泄露凭据。
- **Cookie 持久化**：登录成功后序列化 `JSESSIONID`（及学号、最后登录时间戳），通过 `SecureCrypto.encrypt` 加密后存入 DataStore；App 启动或首次进入教务页时懒加载解密恢复到 `cookieStore`。
- **「记住密码」开关（默认关）**：
  - 默认关闭时，密码仅作参数传入 `login()`，RSA 加密提交后立即释放，**永不落盘**。
  - 用户显式开启后，才将密码经 `SecureCrypto` 加密持久化；关闭开关时立即清空密文。
- **多端密钥补齐**：实现计划中需补齐 `iosMain` 的 `SecureCrypto.ios.kt`（基于 iOS Keychain）；`jvmMain` 现有 `keystore.p12` 使用固定口令，仅作基础混淆，需在说明中提示桌面端安全边界。

### 3.3 失效检测与重登流程
- **统一失效拦截**：所有教务请求复用现有判断——HTTP `300..399`、`401`、`403`，或响应正文首非空字符为 `<`（服务端重定向到登录页 HTML）。
- **自动与手动衔接**：检测到失效时先清空本地有效 `JSESSIONID`；若用户开启「记住密码」且非验证码错误，自动静默重登 1 次并重放请求；重登失败或未开启记住密码时，UI 顶部切换为「会话已过期，点击重新登录」卡片，**下方继续展示本地缓存数据**，不阻断查看历史成绩/考试。

---

## 4. 数据缓存、过期策略与提醒

### 4.1 存储分层
- **DataStore**：会话密文、上次检查时间戳、成绩/考试轻量 Diff 摘要。
- **Room（`MainAppDatabase` 升版 `AutoMigration`）**：结构化列表数据（如 `JwglxtGradeEntity`、`JwglxtLevelExamEntity`），避免 Preferences DataStore 体积膨胀与频繁全量反序列化。

### 4.2 缓存 TTL 与过期标记
| 数据类型 | 缓存介质 | 建议 TTL / 刷新策略 | 过期 UI 标记 |
| --- | --- | --- | --- |
| 个人考试 | DataStore 快照（已有） | **6 小时**静默节流（沿用 `EXAM_CHECK_INTERVAL_MILLIS`） | 展示「上次检查：MM-dd HH:mm」 |
| 成绩 / GPA | Room | **4 小时**自动检查（仅登录态进入教务页时）+ 手动下拉 | 超 24 小时或未登录时标「离线缓存」 |
| 教务课表快照 | 内存 / 临时 JSON | 按需拉取（不自动覆写本地课表） | 展示拉取时间与对比学期 |
| 空教室 | 仅内存 | **10 分钟**短缓存，不跨天持久化 | 仅展示「实时查询于 HH:mm」 |

### 4.3 变更提醒策略（无服务端轮询）
- **仅 App 内前台提醒**：复用 `ExamDiff` 模式为成绩设计 `GradeDiff`（新增出分科目 / 成绩修正）。用户打开「教务」页且距上次检查超过 TTL 时静默拉取，有变更则在「教务」Tab 展示角标及「本次新增 X 门出分」摘要横幅。
- **不做系统级后台轮询**：教务系统依赖校园网/会话且部分场景有验证码，后台 `WorkManager` 高频轮询易失效并耗电；保持「前台进入触发 + 手动刷新」最稳妥。

---

## 5. 交互与体验设计

- **登录后默认落地**：顶部账号区收敛为单行状态条（显示脱敏学号如 `B24****01` + 在线状态 + 退出/重登）；默认落到上次使用的教务子 Tab（首次进入默认「考试」）。
- **成绩按学期分组**：顶部固定「学业概览卡」（已获学分 / 平均绩点，附注「口径以教务系统为准」）；下方按学年学期倒序折叠分组，每门课展示课程名、学分、最终成绩、绩点，点击可展开平时/期末明细（若接口返回），右上角提供「等级考试」切换入口。
- **课表对比（教务 vs 本地）**：复用 `ExamMatcher.normalizeCourseName` 与本地当前课表按「课程 + 星期 + 节次 + 周次」比对，分组展示三类差异：**教务新增**、**本地独有**（保留手工加课/调课）、**时间/教室/教师变更**。用户可单条勾选或一键「仅导入新增 / 按教务更新」，严禁静默覆盖本地课表。
- **空教室查询**：顶部紧凑筛选条——`校区`（仙林 / 三牌楼 / 锁金村，枚举待核验）、`日期`（默认今天，自动映射周次与星期）、`节次`（默认当前及下一大节，支持多选连堂）、`教学楼`；结果按教学楼分组显示教室号与座位数。

---

## 6. 风险、降级与隐私边界

1. **禁止自动化写操作**：绝不封装选课、退课、评教提交、密码修改等 POST 写接口；若成绩因未评教被系统拦截，仅解析提示文案并引导用户自行登录网页端完成评教。
2. **多级降级策略**：
   - 教务个人考试不可用（外网无 VPN / 验证码拦截 / 接口改版）时，无缝回退至现有公开表 `NjuptJwcExamClient`（xlsx + `ExamMatcher`）。
   - JSON 解析沿用 `JwglxtClient.firstString` 多字段候选容错；HTML/API 结构变更时返回可读中文错误，保留离线缓存可见。
3. **隐私与合规**：学号、姓名、Cookie、成绩全部**仅存本地设备**，不经任何第三方中转服务器；不写入 `BACKUP_KEYS`；日志打印严格脱敏（禁止输出密码、Cookie、学号明文）。

---

## 7. 分期实施计划

| 期数 | 目标 | 主要涉及文件 / 模块 | 验收标准 | 预估工作量 |
| --- | --- | --- | --- | --- |
| **Phase 1** | **会话持久化 + 教务框架升级** | `data/api/jwglxt/JwglxtSessionClient.kt`、`DataStoreModule.kt`、`SecureCrypto.ios.kt`、`NavigationComponents.kt`、`ui/exam/` 重构为 `ui/jwglxt/`（保留考试功能） | 重启 App 保持登录态；「记住密码」默认关且关闭时不落盘；考试功能 100% 兼容现有测试与公开表兜底 | **中** |
| **Phase 2** | **成绩、GPA 与等级考试** | `JwglxtGradeApi.kt`、`MainAppDatabase.kt`（新增成绩实体与迁移）、`GradeViewModel.kt`、`GradeTab.kt`（含 `GradeDiff`） | 成绩按学期分组展示、离线可看；出分新增能触发 App 内 Diff 提示；未评教拦截有明确提示 | **中** |
| **Phase 3** | **课表对比与同步** | `JwglxtScheduleApi.kt`、`ScheduleDiffMatcher.kt`、`ScheduleCompareTab.kt`、复用 `CourseTableRepository` | 能准确标出新增/冲突/变更课程；导入后不误删本地自建课程 | **中–大** |
| **Phase 4** | **空教室与校历** | `JwglxtRoomApi.kt`、`JwglxtCalendarApi.kt`、`EmptyRoomTab.kt` | 按校区/日期/节次筛选可用教室；校历可一键辅助校准课表开学日期 | **小–中** |

---

## 8. 里程碑建议（最快提升日常体验）

建议按 **「P1 会话持久化 → P2 查分与出分 Diff → P3 课表比对 → P4 空教室」** 推进：
- **第 1 个可用里程碑（Phase 1 + Phase 2）**：解决「每次进 App 重登教务」和「期末高频查成绩/算绩点」两大痛点，投入产出比最高，且可直接复用现有 `JwglxtClient`、`SecureCrypto` 与 `ExamDiff` 范式，最快交付给南邮学生日常使用。
