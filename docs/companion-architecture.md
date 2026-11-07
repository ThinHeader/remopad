# RemoPad Companion 架构方案（手机 App + 电脑端助手）

> 状态：方案定稿（Win 优先 / Mac 同协议）  
> 日期：2026-11-07（Asia/Shanghai）  
> 背景：纯 `BluetoothHidDevice` → Windows 路径脆弱（配对、描述符切换、MIUI 本机 ASR），改走「手机客户端 + 桌面助手」通信注入。

---

## 1. 角色划分

| 端 | 职责 | 不做 |
|---|---|---|
| **手机 App**（Redmi Turbo 3 / Kotlin，复用现有 remote / keyboard / trackpad UI） | UI、按键/触控手势采集、麦克风采集与（默认）本机 ASR、模式切换、发现与配对 | 不直接向 Windows 注册 HID 描述符；不做小米 ATVV 私有逆向 |
| **电脑助手**（Windows 先做，Mac 同协议） | 接收帧、注入键鼠与文本、可选本机 ASR、托盘状态与权限引导 | 不替代手机 UI；不破解 DRM / 电视私有协议 |

**产品形态**：手机端继续覆盖「小米遥控器 2 Pro 风遥控 + TKL 键盘 + Magic Trackpad 触控板」三模式；对 **PC** 走 Companion；对 **TV/盒子** 可保留现有可选 HID 路径（见 §10）。

**UI 约束（手机）**：顶栏/状态条必须可折叠或隐藏（当前仍偏高，挤占按键区）；默认中文；连接态用细悬浮条或可收起 chip，避免占半屏。

---

## 2. 传输选型（Windows MVP 排序）

**用户确认：蓝牙优先；同网 TCP/WebSocket 仅作回退。**

| 优先级 | 通道 | 适用 | 延迟/体验 | 备注 |
|---|---|---|---|---|
| **P0 主通道** | **Classic BT SPP / RFCOMM** | 手机↔Win 已配对经典蓝牙 | 键鼠目标 **<100ms** | Win 用虚拟 COM / RFCOMM API；稳定流式、实现相对直接 |
| **P1 次选** | **BLE GATT**（自定义 Service/Characteristic） | 经典 BT 不可用或仅 BLE | 通常可 <100ms（注意 MTU/通知频率） | 适合轻量控制帧；大文本/语音文本分片 |
| **P2 回退** | **同 Wi‑Fi TCP 或 WebSocket** | BT 配对失败 / 办公网限制 | 局域网通常 &lt;50ms | **仅备用**；发现可用二维码展示助手 `IP:port` |

**推荐策略**：启动先尝试已绑定 BT 会话（SPP→失败再 BLE）；连不上再提示「扫码连局域网」。密钥/会话令牌在配对时交换，防同网误连。

**不做**：依赖 Android `BluetoothHidDevice` 向 Windows 冒充标准键盘作为 Companion 主路径（可继续作 TV 可选路径）。

---

## 3. 消息协议草稿

统一 **长度前缀 + JSON**（MVP 易调试）；后续可加可选 binary 紧凑帧（鼠标相对位移等高频）。

### 3.1 帧外形

```
[u32 BE length][utf8 JSON object]
```

公共字段：

```json
{
  "v": 1,
  "t": "key|mouse|text|voice|hb|mode|hello|ack|err",
  "id": "uuid-or-seq",
  "ts": 1730960000123
}
```

### 3.2 类型一览

| `t` | 方向 | 字段要点 |
|---|---|---|
| `hello` | 双向 | `role`, `appVer`, `modes[]`, `caps`（asr/text/mouse） |
| `ack` / `err` | 双向 | `ref`, `code`, `msg` |
| `hb` | 双向 | 周期 ~1–2s；超时断开并提示 |
| `mode` | 手机→PC | `mode`: `remote` \| `keyboard` \| `trackpad`（仅影响客户端布局与默认映射，不要求 PC 重绑） |
| `key` | 手机→PC | `action`: `down`\|`up`, `code`（HID usage 或内部枚举）, `mods` |
| `mouse` | 手机→PC | `dx`,`dy` 或绝对可选；`btn`；`wheel`；`action` |
| `text` | 手机→PC | `text` Unicode；用于 ASR 结果与粘贴式输入 |
| `voice` | 手机→PC | `phase`: `start`\|`stop`\|`partial`\|`final`；`text?`；后期可加 `pcm` 元数据 |

**注入语义**：

- 遥控方向键 / 媒体键 → `key`（PC 映射为方向、Enter、Backspace、音量等可配置表）
- 键盘模式 → `key` 或整词 `text`（中文上屏优先 `text`）
- 触控板 → `mouse` 相对移动 + 点击/滚动
- 语音 → 默认手机出 `voice.final` + `text`，PC `insertUnicode`

心跳与 `mode` 不触发输入；切模式**不断开**传输会话。

---

## 4. Windows 注入与权限

- **主键鼠注入**：`SendInput`（相对鼠标、按键扫描码/虚拟键）。多数场景**不需要**辅助功能（Accessibility）权限。
- **Unicode 文本**：`SendInput` + `KEYEVENTF_UNICODE`，或剪贴板粘贴兜底（中文长句更稳时可选）。
- **前台窗口**：注入打到当前焦点；助手托盘提示「请点击目标窗口」。
- **权限/防护**：部分杀软/企业策略拦截模拟输入 → 引导加白；UAC 高完整性窗口可能吃键 → 文档说明以普通 App 窗口为主。
- **不默认**走 UI Automation 全树操作；仅当 SendInput 不够（如特殊控件）再考虑 UIA 作后期增强。

---

## 5. Mac（同规划，后做）

- **同一套线协议**（§3）；传输层同样 BT-first + LAN fallback。
- 注入：`CGEvent` / `CGEventPost`；文本可用 UTF-16 事件或粘贴。
- 权限：辅助功能 / 输入监控一次性授权；托盘引导与 Win 对称。
- 工程：可与 Win 共用协议库（Rust 核心或文档化 schema）；UI 壳可分开。

---

## 6. 语音路径（用户已改：不走手机识别）

**MVP（对齐小米「遥控采音、主机识别」语义，自有协议）**：

1. 手机按住说话 → 只采麦克风 PCM（建议 16 kHz 单声道）  
2. 经 Companion 蓝牙通道流式发给电脑助手（`voice` 帧：`start` / `pcm` 分片 / `stop`）  
3. **电脑端 ASR**（**已选定**：Windows 自带语音 / Speech Recognition 本机优先；可选后续换其它引擎）→ `insertUnicode` 上屏  
4. 手机 UI 只显示「正在传音 / 电脑识别中」，**不做** `SpeechRecognizer` / 系统语音面板

**不做**：手机本机 ASR；逆向小米 ATVV 打电视小爱。  
错误需中文可读：无麦克风权限、蓝牙带宽不足、电脑无语音引擎、未连助手。

---

## 7. 发现 / 配对 UX

1. **BT 主路径**：PC 助手可被发现 / 显示配对码；手机选「RemoPad Helper」→ SPP 连接 → `hello` 交换能力。  
2. **BLE**：同一品牌名；GATT 写命令特征、通知事件特征。  
3. **LAN 回退**：助手托盘「显示连接二维码」= `remopad://ws/<ip>:<port>/<token>`；手机扫码连 WebSocket/TCP。  
4. 顶栏仅显示细状态（BT/LAN、延迟粗估）；**可一键收起**，把垂直空间还给遥控键区。  
5. 断线自动重试 BT，再提示扫码。

---

## 8. MVP（约 1 周）vs 后期

### MVP（Windows + 手机）

- 传输：SPP 主路径 + LAN WebSocket 回退（BLE 可 stub）  
- 协议：`hello/hb/key/mouse/text/voice/mode`  
- 注入：方向/确认/返回、基础键盘、触控板移动点击滚动、ASR 文本上屏  
- 托盘助手：连接状态、二维码、开机可选  
- UI：折叠顶栏、中文、三模式复用现有布局  
- 延迟：键路径目标 <100ms（本机测量）

### 后期

- BLE 完整主备、binary 鼠标帧、PC 端 ASR 流  
- Mac 助手、键位映射编辑、多设备配置文件  
- TV/盒子继续独立 HID 可选包，不与 Companion 强耦合

---

## 9. 技术栈建议

| 层 | 选型 | 理由 |
|---|---|---|
| 手机 | **现有 Kotlin Android 工程**（`android_lab` UI 复用） | 模式与皮肤已有；只换「HID 后端 → Companion 传输后端」 |
| Windows 助手 | **C# / .NET 8 + 托盘（WinUI 3 或 WPF 精简壳）** | `SendInput`、蓝牙 RFCOMM/BLE API、安装与托盘生态成熟；一周 MVP 更快 |
| 备选 | Rust + egui/tray | 跨 Win/Mac 核心香，但 BT 与签名分发成本更高 → **二期再抽核心** |
| 协议 | JSON 长度前缀；schema 单文件共享 | 双端可先手写，再考虑 codegen |

**选定：Windows MVP = C#/.NET 托盘应用**；协议文档与样例帧固定，Mac 跟进时复用。

---

## 10. 迁移与双路径

- **Companion = PC 默认路径**（本方案）。  
- **既有 Android `BluetoothHidDevice`**：保留为 **TV/机顶盒可选**，与 Companion 后端切换（设置里「连接电视 / 连接电脑」）。  
- 切电脑模式时不注册冲突 HID；避免「系统只允许一个 HID App」类失败。  
- 版本：手机与助手 `hello.caps` 协商；旧手机连新助手可降级功能并中文提示升级。

---

## 11. 合规与边界

- 不绕过 DRM、不破解流媒体。  
- 不逆向小米 ATVV 作 Companion/电视语音。  
- 局域网令牌防误连；不默认公网暴露端口。

---

## 12. 成功标准（MVP）

1. 红米 Turbo 3 ↔ Win11：BT SPP 连上后方向键/点击延迟体感可用（目标 <100ms）。  
2. 语音：按住说话 → 文本出现在记事本焦点。  
3. 三模式切换不要求用户在 Windows「删除设备再发现」。  
4. 顶栏可折叠，竖屏遥控区按键完整可见。  
5. BT 失败时扫码 LAN 可完成同一套操作。
