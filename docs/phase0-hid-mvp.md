# RemoPad 技术方案确认页（Phase 0）

> 产品工作名：`remopad`（可选后续推 ThinHeader PRIVATE）  
> 文档性质：技术可行性确认 + MVP 落地建议（非营销承诺）  
> 调研日期：2026-11-07（Asia/Shanghai）  
> 状态：**待用户确认后进入代码验证**

---

## 0. 一页结论（给拍板用）

| 议题 | 结论 | 置信度 |
|------|------|--------|
| Android 手机作为 HID **外设（Device/Peripheral）** | **可行**。公开 API：`BluetoothHidDevice`（API 28+），可注册 SDP + Report Descriptor，并用 `sendReport` 发按键 | 高（官方文档 + 多开源实现） |
| 用 `flutter_blue_plus` 直接做 HID 设备端 | **不可行**。该库仅 BLE **Central**；且明确不支持 Bluetooth Classic。HID 键盘/鼠标/遥控器属于 Classic HID Device 路径 | 高（pub.dev 官方 README） |
| 推荐工程路径 | **Android 原生 HID 插件（Kotlin）+ Flutter UI**；先做最小原生验证 APK，再包成 Flutter plugin | 高 |
| 「仿 RC003-MS」合法边界 | 可设 **设备名 / description / provider / subclass / 标准 HID Report Descriptor**；公开 API **未提供自定义 VID/PID**。不可承诺破解私有协议或 1:1 复刻官方语音链路 | 高 |
| iOS 做同类「手机当遥控器」 | **当前公开 API 基本不可行**（无 Classic HID Device 外设能力；Core Bluetooth 仅为 BLE；MFi/External Accessory 不解决「App 把自己变成 HID 键盘」） | 高 |
| BLE vs Classic | 产品可「双模身份 / 语音侧偏 BLE」；但 **按键主路径在 Android 上必须走 Classic `BluetoothHidDevice`**。社区注明 Android App **无法**在系统 GATT Server 上注册 HOGP UUID `0x1812` | 中高（官方 API + 社区工程经验，真机待验） |

**下一刀代码（确认后立刻开工）：**  
`android/` 最小 Kotlin 工程 → `getProfileProxy(HID_DEVICE)` → `registerApp(SUBCLASS2_REMOTE_CONTROL + Consumer/Keyboard descriptor)` → 配对到目标电视 → `sendReport` 验证方向/OK/返回/音量，并打点延迟。

---

## 1. 技术方案确认页

### 1.1 Android HID 可行性

**结论：可行，且是 RemoPad Android 主路径。**

依据（公开）：

1. [Android Developers — BluetoothHidDevice](https://developer.android.com/reference/android/bluetooth/BluetoothHidDevice)（API 28+）
   - `registerApp(BluetoothHidDeviceAppSdpSettings, …)`
   - `connect` / `disconnect` / `sendReport` / `replyReport`
   - 子类常量含 `SUBCLASS2_REMOTE_CONTROL`
2. [BluetoothHidDeviceAppSdpSettings](https://developer.android.com/reference/android/bluetooth/BluetoothHidDeviceAppSdpSettings)  
   可配置：`name`、`description`、`provider`、`subclass`、`descriptors`（Report Descriptor，最大 2048 bytes）
3. 开源先例（仅作互操作参考，非产品依赖）：
   - [jqssun/android-bt-remote](https://github.com/jqssun/android-bt-remote)
   - [raghavk92/Kontroller](https://github.com/raghavk92/Kontroller)
   - [Devdas-gupta/linkpad](https://github.com/Devdas-gupta/linkpad)
   - [pablopenna/blugaemand](https://github.com/pablopenna/blugaemand)

**关键约束（必须写入产品预期）：**

- `minSdk` ≥ 28（Android 9）
- 权限：`BLUETOOTH_CONNECT`（Android 12+）；旧版需 legacy Bluetooth 权限
- 同一时刻仅一个 App 可注册 HID Device；注册后系统 HID Host 服务会被禁用直至 unregister
- App 若不在前台可能被自动 unregister（官方行为）→ MVP 需 Foreground Service 保活策略
- **部分 OEM 裁剪/禁用 HID Device Profile** → 需真机兼容性矩阵（Kontroller 等项目明确提到）
- 蓝牙链路本身加密由系统栈负责；App 侧勿明文上传语音/按键日志到云（默认本地）

**关于「BLE 优先」与产品表述对齐：**

| 通路 | RemoPad 用途 | Android 公开能力 |
|------|--------------|------------------|
| **Bluetooth Classic HID Device** | 方向/OK/返回/音量等按键（P0） | ✅ `BluetoothHidDevice` |
| **BLE GATT（自研服务）** | 可选：配对辅助、状态、文本/AI 指令通道（若电视/盒子另有配套接收；否则仅本机侧） | ✅ 可做 GATT Server/Client；⚠️ **不能**期望用 App 注册标准 HOGP `0x1812` 当系统级 BLE HID |
| **SPP/RFCOMM** | 老设备兼容器：仅当目标明确支持自定义串口遥控协议时 | ⚠️ 可选 P2+；非小米标配遥控器路径 |
| **红外** | 非小米/无蓝牙主机时的降级（需手机有 IR 发射器） | 可选评估；**不做全品牌码库扫库** |

> 产品文案可写「BLE 辅助 + Classic HID 按键」；技术实现上 **按键以 Classic HID 为准**，避免误判为「纯 BLE HOGP」。

### 1.2 目标电视 / 盒子型号假设（待确认占位）

| 字段 | 当前值 | 说明 |
|------|--------|------|
| 优先品牌 | 小米 / Redmi 电视与盒子 | 产品约束 |
| 对标实体遥控 | 小米遥控器 2 Pro，型号倾向 **RC003-MS** | 用户偏好；非官方 SDK 授权声明 |
| 目标主机列表 | **【待用户提供】** | 例：小米电视 EA65 / 小米盒子 4S Pro / Redmi 智能电视 X … |
| 系统版本 | **【待确认】** | Android TV / PatchWall / 具体 MIUI TV 版本影响配对与按键解释 |
| 配对操作（用户侧流程参考） | 电视端相关入口；实体遥控常见为 **同时长按「主页 + 菜单」约 5 秒** 进入配对广播 | 社区/帮助文档常见描述；以目标机 UI 文案为准 |
| 兼容策略 | 标准 HID Consumer Control + Keyboard 导航优先；名称可倾向 RC003 风格 | **不**声称「官方认证替代」 |

**社区侧公开/半公开身份信息（仅作参考，须真机核对）：**

| 项 | 社区报告值 | RemoPad 态度 |
|----|------------|--------------|
| 型号字符串 | `RC003` / `RC003-MS` | 可作为 SDP `name` 倾向；是否被电视特殊优待 **未证实** |
| 蓝牙显示名 | 「小米蓝牙语音遥控器」等 | 可配置 SDP name；法律/商标使用需产品侧合规审 |
| VID / PID | 社区仓库常见写法 `VID 0x2717` / `PID 0x32B8` | **Android 公开 `BluetoothHidDeviceAppSdpSettings` 不提供设置 VID/PID**；不得在文档中当作「我们已可伪装」的承诺。若需核对：用真机 RC003 在主机侧抓 PnP/蓝牙属性 |

> 来源示例（第三方笔记，非小米官方规格书）：[MIC-RC003-Windows](https://github.com/zhaozhuque/MIC-RC003-Windows)、[axonkey](https://github.com/leowzz/axonkey) 等。**未证实 = 需真机抓包/公开规格确认。**

### 1.3 iOS：Core Bluetooth / MFi 限制（一页说清）

| 能力 | iOS 公开结论 | 对 RemoPad |
|------|--------------|------------|
| App 作为 **Bluetooth Classic HID Device**（把 iPhone 变成遥控器外设） | **无公开 API** | ❌ 无法复刻 Android 主路径 |
| Core Bluetooth | **仅 BLE/GATT**（Central/Peripheral GATT），不是 Classic HID | ❌ 不能发标准 HID 键盘报告给电视的 Classic HID Host |
| 系统级 HID 键盘 | iOS 可作为 **主机** 连接外置键盘；App **不能**把自己注册成系统 HID 外设 | ❌ |
| External Accessory / MFi | 面向 MFi 配件通信；**不是**「App 伪装成 HID 遥控」的方案 | ❌ 不作为 MVP 路径 |
| BLE 自研协议遥控 | 仅当 **电视端有配套 App/系统服务** 接收时可行 | ⚠️ 超出「无电视端安装、纯 HID」产品假设 |

**iOS 阶段结论（P2）：**  
Phase 0–1 **不做 iOS 遥控器外设**。可选远期：① 仅做「遥控配置同步 / 云场景」非 HID；② 若未来 Apple 开放相关能力再评估；③ 不把 MFi 写成「能解决手机当 HID 遥控」的捷径。

---

## 2. 「仿 RC003-MS」合法互操作边界

### 2.1 可以做（合法互操作 / 标准协议）

1. **标准 HID 报告**：Usage Page Consumer `0x0C`、Keyboard `0x07`、Generic Desktop `0x01` 等，按 [USB HID Usage Tables](https://usb.org/sites/default/files/hut1_7.pdf) 发送主机可理解的按键。
2. **SDP 展示名与描述**：`BluetoothHidDeviceAppSdpSettings` 的 name/description/provider；subclass 可用 `SUBCLASS2_REMOTE_CONTROL`。
3. **配对流程引导**：指导用户在电视蓝牙设置中发现并配对手机（流程对齐实体遥控的「进配对模式」体验，但实现是手机注册 HID App）。
4. **本机语音**：`SpeechRecognizer` → 文本；默认本地/用户显式同意才上云；文本如何送达电视 AI（键盘输入模拟 / 若存在公开接收通道）需单独验证。
5. **按键映射与场景模式**：纯 App 侧逻辑（电视/抖音/AI 配置档）。

### 2.2 不可以承诺 / 不应作为卖点

1. **破解或复刻未公开私有协议**（含社区所述 ATVV 语音私有 GATT 链路的「完整兼容官方麦克风键行为」——那是实体 RC003 → 主机的方向，且涉及非公开细节）。
2. **宣称已获得小米官方认证或 100% 替代官方遥控**。
3. **在公开 Android API 下保证 VID/PID 与 RC003 一致**（API 未暴露该能力）。
4. **万能红外全品牌码库、绕过 DRM/付费墙、破解闭源电视应用**。
5. **依赖 MacroDroid / Tasker 作为产品运行时**（仅允许内部验证脚本）。

### 2.3 语音路径对比（避免路线混淆）

| 路径 | 说明 | RemoPad 选择 |
|------|------|--------------|
| 实体 RC003 → 主机 ATVV 语音流 | 社区项目（如 open-voice-bridge）描述为 BLE GATT + 编解码；属「读真遥控」方向 | **不作为**手机伪装主路径 |
| 手机 SpeechRecognizer → 文本 → 经 HID 键盘输入 / 自研通道发给电视 AI | 标准 API + 合法互操作 | **P1 主选**；默认不上云 |

---

## 3. flutter_blue_plus 角色核实

| 问题 | 答案 | 来源 |
|------|------|------|
| 是否支持 HID Host？ | 不支持 Classic HID；只做 BLE GATT Central | [pub.dev/flutter_blue_plus](https://pub.dev/packages/flutter_blue_plus) |
| 是否支持 HID Peripheral/Device？ | **否** | 同上：「BLE Central Role only」；「Bluetooth Classic is not supported」 |
| 能否替代 `BluetoothHidDevice`？ | **不能** | 技术栈不匹配 |
| RemoPad 是否还用它？ | **P0 不用**。若 P1+ 需要扫描 BLE 配件/传感器可另议；与 HID 按键解耦 | 架构建议 |

**结论：必须 Android 原生（或自研 Flutter Plugin 封装 `BluetoothHidDevice`）。**  
社区有 `universal_bluetooth_classic` 等宣称 HID，但成熟度/维护风险需另评；MVP **直接封装官方 API** 更可控。

---

## 4. 交付节奏（写入路线图）

| 阶段 | 名称 | 交付物 | 预估 |
|------|------|--------|------|
| **①** | **技术方案确认页**（本文） | 可行性、边界、架构、映射草案、待拍板项 | 本周 |
| **②** | **Android MVP** | 配对 + 方向/确认/返回/音量 + 基础 UI；延迟打点 | 约 2 周可验证 |
| **③** | 自定义映射 + 场景模式 | 单击/双击/长按；电视/抖音/AI 配置档一键切换 | MVP+1 |
| **④** | 语音通路 | SpeechRecognizer → 文本发送策略；隐私开关 | MVP+1～2 |
| **⑤** | 手势 / 悬浮球 / NFC | 增强交互；非阻塞主路径 | 后续 |
| **⑥** | 可选推 ThinHeader PRIVATE | 工作名 `remopad`；代码与文档脱敏后内部预览 | 视 ② 验证结果 |

---

## 5. MVP 范围（2–3 周可验证）

### P0（必须当场可演示）

- [ ] 手机注册为 HID Remote（`SUBCLASS2_REMOTE_CONTROL` 或 COMBO）
- [ ] 与至少 1 台目标电视/盒子完成蓝牙配对与连接
- [ ] 按键：上/下/左/右、OK/确认、返回、音量+/-
- [ ] 基础 UI：连接状态、按键面板、错误提示（OEM 不支持 HID 时可读）
- [ ] 延迟：按下 → 主机响应 **目标 &lt;100ms**（仪表：手机侧 sendReport 时间戳 + 摄像机/主机侧日志；记录 P50/P95）
- [ ] 隐私：无按键内容上传；蓝牙使用系统加密链路

### P1

- [ ] 语音：系统 `SpeechRecognizer` → 文本；用户开关「允许网络识别」；默认尽量本地/离线引擎
- [ ] 文本送达：优先验证「HID 键盘逐字输入到焦点」；电视 AI 深链 **未证实则标实验项**
- [ ] 按键自定义：单击/双击/长按状态机
- [ ] 场景模式：电视 / 抖音 / AI 三套映射一键切换

### P2

- [ ] 手势、悬浮球、NFC 一碰进场景
- [ ] iOS 评估结论固化为产品说明（本文 1.3）
- [ ] 非小米设备：可选红外降级（**仅用户确认需要且机型有 IR 时**）
- [ ] SPP 兼容器：仅针对明确协议的老设备

---

## 6. 推荐架构

### 6.1 选型建议（需用户拍板）

**推荐：A — 先 Android 原生最小验证，再 Flutter 插件骨架**

| 方案 | 优点 | 缺点 | 建议 |
|------|------|------|------|
| **A. 纯 Kotlin 最小 APK 验证 → 再抽 `remopad_hid` Flutter Plugin + Flutter UI** | 最快验证 HID/OEM/延迟；问题定位清晰 | 短期两套 UI | **推荐** |
| **B. 直接 Flutter 工程 + MethodChannel 空壳同步写插件** | 最终形态一步到位 | 首周被 Flutter 工程噪声干扰 | 若团队 Flutter 极熟可选 |
| **C. 纯 Flutter + flutter_blue_plus** | — | **技术不可行** | 否决 |

### 6.2 目标目录结构（Flutter 为主仓时）

```text
remopad/
├── README.md
├── docs/
│   └── phase0-hid-mvp.md          # 本文
├── apps/
│   └── remopad_app/               # Flutter UI（阶段②中后期）
├── packages/
│   └── remopad_hid/               # Flutter plugin
│       ├── lib/
│       │   └── remopad_hid.dart   # Dart API：connect/sendKey/scenes
│       └── android/
│           └── src/main/kotlin/…/ # BluetoothHidDevice 封装
├── android_lab/                   # 阶段②前：纯原生验证工程（可先建）
│   └── app/src/main/java|kotlin/
└── tools/
    └── latency_probe/             # 延迟打点脚本/说明
```

### 6.3 关键模块清单

| 模块 | 职责 |
|------|------|
| `HidDeviceService` | 获取 `BluetoothHidDevice` proxy；register/unregister；前台服务 |
| `HidSdpConfig` | 设备名、subclass、Report Descriptor 字节数组 |
| `HidReportEncoder` | 逻辑键 → report 字节；按下/抬起；消费页与键盘页 |
| `HidConnectionManager` | 已配对设备列表、connect、状态回调、重连 |
| `KeyEventPipeline` | 单击/双击/长按检测 → 映射表查找 → encoder |
| `SceneProfileStore` | 电视/抖音/AI 映射 JSON；一键切换 |
| `VoiceToTextFacade` | SpeechRecognizer 封装；隐私开关；输出文本事件 |
| `LatencyProbe` | 可选：每次 sendReport 记录 monotonic 时间 |
| `Flutter Plugin Bridge` | MethodChannel / Pigeon：`register` `connect` `sendKey` `setScene` |

### 6.4 下一刀具体代码任务（可执行）

1. 新建 `android_lab` Application + 权限 Manifest  
2. `BluetoothAdapter.getProfileProxy(ctx, listener, BluetoothProfile.HID_DEVICE)`  
3. `registerApp` + 最小 Consumer+Keyboard descriptor  
4. Activity：列出 bonded 设备 → `connect` → 按钮触发 `sendReport`  
5. 在目标电视上验证；记录机型/系统/是否成功  
6. 通过后：迁入 `packages/remopad_hid`，Flutter 只做面板

---

## 7. 最小按键 HID Report 映射表草案

> 来源：USB-IF **HID Usage Tables**（Consumer Page `0x0C`、Keyboard/Keypad Page `0x07`、Generic Desktop `0x01`）。  
> 具体 Report Descriptor 布局（bitmap vs 数组、Report ID）在实现时固定一版并与电视实测；下表给 **Usage 语义**，禁止编造未核实的厂商私有 usage。

### 7.1 推荐双集合 Descriptor（MVP）

1. **Report ID 1 — Keyboard（Page 0x07）**：方向与确认/返回（兼容性通常最好）  
2. **Report ID 2 — Consumer Control（Page 0x0C）**：音量等媒体键  

（也可做成单一 Consumer 集合；以真机为准。开源 Android HID 遥控多采用 Keyboard+Consumer combo。）

### 7.2 逻辑键 → Usage（草案）

| 逻辑键 | 建议 Usage Page | Usage ID | 说明 | 状态 |
|--------|-----------------|----------|------|------|
| 上 | 0x07 Keyboard | `0x52` (Up Arrow) | 标准键盘上箭头 | 公开 |
| 下 | 0x07 | `0x51` (Down Arrow) | | 公开 |
| 左 | 0x07 | `0x50` (Left Arrow) | | 公开 |
| 右 | 0x07 | `0x4F` (Right Arrow) | | 公开 |
| OK / 确认 | 0x07 | `0x28` (Enter) | 部分电视亦接受 Consumer Select | 公开；电视差异 **待测** |
| 返回 | 0x0C Consumer | `0x0224` (AC Back) | 亦有实现用 Keyboard Escape `0x29` | 公开；**双策略可配置** |
| 主页 | 0x0C | `0x0223` (AC Home) | | 公开 |
| 菜单 | 0x0C | `0x0040` (Menu) | | 公开 |
| 音量+ | 0x0C | `0x00E9` (Volume Increment) | | 公开 |
| 音量− | 0x0C | `0x00EA` (Volume Decrement) | | 公开 |
| 静音 | 0x0C | `0x00E2` (Mute) | P1 | 公开 |
| 播放/暂停 | 0x0C | `0x00CD` (Play/Pause) | 场景映射用 | 公开 |
| 语音键 | — | — | RemoPad：**不**复刻 RC003 ATVV；改为触发本机识别 | 产品定义 |
| 电源 / TV 输入等 | — | TBD | 需目标电视实测哪些 Usage 生效 | **TBD** |

### 7.3 报告时序（所有按键通用）

1. 发送 **按下** report（对应 bit 或 keycode 置位）  
2. 短延迟或立即发送 **抬起**（全 0）——音量等 RTC 类键若只发按下不抬起，主机会视为长按连发（公开 HID 实践）  
3. 长按：按产品状态机重复「按下」或依赖主机自动 repeat（**待测**，默认 App 侧控制节奏）

### 7.4 设备身份字段（可配置 vs 不可承诺）

| 字段 | 可否由 App 设置 | MVP 建议 |
|------|-----------------|----------|
| SDP Name | ✅ | 可倾向「RC003」风格或「RemoPad」；A/B 测试电视识别率 |
| Description / Provider | ✅ | 如实或中性描述 |
| Subclass | ✅ | `SUBCLASS2_REMOTE_CONTROL` |
| Report Descriptor | ✅ | 标准 Usage，见上表 |
| VID / PID | ❌ 公开 API 无 | **需真机抓包/公开规格确认**；不承诺伪装 |

---

## 8. 安全、隐私与合规

- 蓝牙：使用系统 BT 栈配对与链路加密；不自实现明文通道传敏感数据  
- 语音：默认本地；网络识别需显式开关；不上传原始音频除非用户同意  
- 日志：默认无按键内容；调试开关仅开发构建  
- 文案：兼容/互操作，不宣称破解、官方认证、绕过 DRM  
- 商标：「小米」「RC003」等用于兼容说明时遵循品牌合规（产品法务）

---

## 9. 风险与未证实项

| 风险 | 影响 | 缓解 |
|------|------|------|
| OEM 禁用 HID Device | 部分手机无法注册 | 兼容性列表；启动时检测并提示 |
| 电视只认特定 HID 描述符/名称 | 按键无响应 | 多套 descriptor 配置；真机迭代 |
| 前台限制导致 unregister | 断连 | Foreground Service + 用户教育 |
| &lt;100ms 未达标 | 体验差 | QoS 设置、减少跨线程、避免 Flutter 路径在 P0 热路径 |
| 语音文本无法进入电视 AI | P1 缩水 | 降级为「输入框打字」；深链标实验 |
| iOS 用户预期 | 客诉 | 商店与文档明确 Android-first |

---

## 10. 需要用户提供

请补充后，阶段②机型矩阵才能封板：

1. **电视 / 盒子准确型号与系统版本**（至少 1 台主力机；越多越好）  
2. **试机 Android 手机型号与 Android 版本**（建议含 1 台小米/红米 + 1 台其他品牌，便于发现 OEM 裁剪）  
3. **是否需要测试非小米红外降级**（是/否；若是，提供带 IR 的试机）  
4. **拍板架构节奏**：先 `android_lab` 原生验证（推荐）还是直接 Flutter 插件骨架  
5. **SDP 设备名策略**：显示「RemoPad」还是倾向 RC003 风格名称做 A/B（涉及商标与预期管理）

---

## 11. 公开来源索引

1. Android `BluetoothHidDevice` — https://developer.android.com/reference/android/bluetooth/BluetoothHidDevice  
2. `BluetoothHidDeviceAppSdpSettings` — https://developer.android.com/reference/android/bluetooth/BluetoothHidDeviceAppSdpSettings  
3. flutter_blue_plus — https://pub.dev/packages/flutter_blue_plus（Central only；无 Classic）  
4. USB HID Usage Tables — https://usb.org/sites/default/files/hut1_7.pdf  
5. 开源 HID 外设示例：android-bt-remote、Kontroller、linkpad、blugaemand  
6. Apple QA1657 External Accessory / MFi — https://developer.apple.com/library/archive/qa/qa1657/_index.html  
7. RC003 社区互操作笔记（非官方）：MIC-RC003-Windows、axonkey、open-voice-bridge、MoteDeck 帮助文档  

---

## 12. 修订记录

| 日期 | 变更 |
|------|------|
| 2026-11-07 | Phase 0 初稿：可行性、边界、MVP、架构、映射草案、交付节奏、待用户项 |
