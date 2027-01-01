# Cirno vivo 深度睡眠版

本仓库基于 [Adkimsm/Cirno](https://github.com/Adkimsm/Cirno) 的
`9-202612311005` 版本（上游提交
`72dff5f0e6b5857d64f69945162c974fe93c9350`），合并并整理了手机端
`9-202612261514` 版本中的定制功能。

- 包名：`io.github.adkimsm.cirno`
- 版本：`9-2027010110047-vivo`
- 关于页说明：**基于 Cirno 9-202612311005版本，新增深度睡眠功能**

> 兼容性说明：深度睡眠功能仅在 vivo 设备的 OriginOS 6 和 OriginOS 7 上实测通过；
> 其他品牌、AOSP 或其他 OEM ROM 尚未验证。

## 与原版的完整差异

下面列出本分支相对上游提交 `72dff5f0e6b5857d64f69945162c974fe93c9350` 的全部行为改动。
完整的逐行代码差异保存在 `Cirno-customizations.patch`。

### 版本与关于页

- `versionName` 从上游按构建时间生成的动态版本改成固定值 `9-2027010110047-vivo`。
- 管理器版本和设置页版本不再显示构建时间、版本代码或调试标记，直接显示 `9-2027010110047-vivo`。
- Material 和 Miuix 两套关于页都移除了原版的版本徽章，改为显示「基于 Cirno 9-202612311005版本，新增深度睡眠功能」。
- 移除了原版用于拼接构建版本信息的 `AboutLinks.versionBadge()` 和 `AboutLinks.miuixVersionText()`。

### 新增离线深度睡眠

- 新增 `offlineSleepEnabled`、`offlineSleepDelay`、`offlineSleepWhitelist`、`offlineSleepDisableBluetooth` 四个 GlobalSettings 配置项。
- 默认关闭深度睡眠；默认进入延迟为 60 分钟，可在 0～60 分钟之间以 1 分钟为步长设置，底层继续以秒保存。
- 进入条件必须同时满足：功能已开启、屏幕熄灭、Wi-Fi 关闭、移动数据关闭、当前没有通话。无活动 SIM 时按移动数据关闭处理。
- 系统状态无法读取时采用 fail-open，不会因为未知状态误进深度睡眠。
- 条件连续满足设定的延迟后才进入；亮屏、开启 Wi-Fi/移动数据、来电等都会取消当前计时。重新满足条件后从头计时。
- 使用 `AlarmManager.setExactAndAllowWhileIdle` 精确定时；系统拒绝精确闹钟时退回线程计时。闹钟触发时会重新读取真实状态，不直接相信计时前的状态。
- 同时监听亮灭屏、Wi-Fi、移动网络、通话、蓝牙和 `mobile_data<订阅 ID>` 等设置变化，状态变化后立即重算。
- 新增 `OfflineSleepRoles`：系统应用、Cirno 自身、默认短信应用和默认拨号应用自动豁免。
- 新增用户深睡白名单。支持用裸包名豁免所有用户、用 `包名#用户 ID` 精确到用户，以及用 `!包名#用户 ID` 覆盖裸包名、取消指定用户的豁免。
- 深睡生效时冻结其余非系统应用；新应用清单变化会在 75 ms 合并刷新后加入或移出保护范围。
- 深度睡眠只恢复由它自己接管的应用：退出时逐个解冻并交还正常冻结策略，不改写用户原来的白名单、黑名单或冻结模式。

### 深睡期间的冻结与唤醒锁

- `OfflineSleepService.restricts()` 成为冻结路径上的额外限制层，优先于普通冻结豁免；配置中的普通豁免不能绕过正在生效的深度睡眠。
- `FreezerService.thaw()` 对受限应用增加最多 1 秒的临时冻结，避免同步组件或服务恢复后长期留在后台。
- `temporaryUnfreezeIfNeed()` 仅允许因 Binder 或 Provider 同步调用而临时解冻受限应用，解冻最多 1 秒，不能变成永久白名单。
- `FreezerHandler` 不再让音频活跃证据触发的冻结覆盖深度睡眠限制。
- `WakeLockHook` 对受限 UID 的 PARTIAL_WAKE_LOCK 设置禁用状态，但保留锁的注册，退出深睡后由系统重新计算并恢复。
- 共享唤醒锁只有在所有归属 UID 都受限时才禁用；只要包含未受限 UID，就保留原行为。
- 针对部分 OEM 的优化调用路径增加唤醒锁状态协调和 ART 方法去优化，确保热 `system_server` 中也能执行受限状态切换。

### 深睡蓝牙

- 进入深度睡眠时可按设置关闭蓝牙；使用独立的 `CirnoOfflineSleep` 归因上下文发起系统请求。
- 只记录并恢复由 Cirno 关闭的蓝牙，用户原本就关闭的蓝牙不会被擅自打开。
- 处理异步的 ON、OFF、TURNING_ON、TURNING_OFF 状态；关闭请求尚未完成时退出，会等待状态落定后再恢复。
- 用户手动重新打开蓝牙时以用户操作为准，本次深睡期间不再反复关闭。
- 配置热重载或服务退出时，会完成原本由 Cirno 持有的蓝牙恢复，避免状态无人接管。

### 配置保存与热更新

- 深睡配置支持单字段保存：写入同目录临时文件，设置 `system:system`、`0660` 和 SELinux 上下文后原子替换，避免写坏整个 GlobalSettings。
- `ConfigManagerJson.saveConfigSU()` 增加同步保护，避免普通保存和深睡单字段保存并发覆盖。
- `ConfigFileObserver` 新增 `MOVED_TO` 事件监听，能收到原子替换后的配置变化。
- 配置变化时调用 `OfflineSleepService.refresh()`；普通配置保存不会无条件重扫整个应用列表。
- 热重载前会注销广播接收器、ContentObserver 和计时回调，并释放由 Cirno 持有的深睡状态。
- 旧配置字段 `offlineSleepCloseBluetooth` 和 `offlineSleepBluetoothDelaySeconds` 继续保留以兼容旧备份，但深度睡眠不再读取这两个旧选项。
- 旧延迟值会向上规整到整分钟边界，并限制在 0～60 分钟。

### 界面改动

- Material 和 Miuix 两套设置页的冻结设置组都新增深度休眠入口。
- 设置页可以开关深度睡眠、开关“休眠时关闭蓝牙”、调整 0～60 分钟延迟；未开启深度睡眠时蓝牙开关禁用。
- 两套应用详情页都新增“深度睡眠白名单”开关，并按应用和用户保存。
- 系统应用、Cirno、默认短信和默认拨号应用会显示“系统已豁免深度休眠”，开关锁定为开启。
- Material 通用组件增加可组合分区内容、开关无障碍描述和滑块禁用状态，用于承载新设置页。
- 中英文资源都新增深度睡眠标题、说明、延迟、白名单、内置豁免和保存失败提示。

### 关闭应用内更新

- `UpdateChecker.checkForUpdate()` 固定返回空结果，不再访问上游更新接口。
- 手动更新入口的 `startUpdateCheck()` 改为空操作。
- 关于页仍保留上游、原始项目和 Telegram 等链接，只移除构建版本徽章和应用内更新检查。

### 新增测试

- 新增离线深睡进入条件、连续计时与取消计时测试。
- 新增深睡白名单解析、按用户覆盖、配置单字段修改和旧字段兼容测试。
- 新增深睡信号筛选、唤醒锁策略和蓝牙归属恢复测试。
- 新增 Material/Miuix 深睡设置保存逻辑测试。

### 手机侧配置差异

以下内容属于这台 vivo 手机的用户配置，没有写死为源码默认值：微信主应用和分身、闲鱼主应用和分身已加入 Cirno 应用白名单；微信主应用和分身已加入网络消息应用；微信主应用和分身已设为不进行电池优化，Android 白名单包含 `com.tencent.mm`。

## 源码与同步

`Cirno-customizations.patch` 记录了相对 Cirno `9-202612311005` 源码的全部定制改动。
以后上游发布新版本时，可按以下步骤同步：

1. 从新版 APK 的 `META-INF/version-control-info.textproto` 确认上游提交，并检出对应源码。
2. 尝试执行 `git apply --3way Cirno-customizations.patch`。
3. 若出现冲突，按离线深睡、深睡蓝牙、配置热更新、界面入口和更新检查五部分逐项移植。
4. 保留本文件中的版本说明，按新版本更新 `versionName` 与关于页文字。
5. 执行 `gradlew.bat :app:testDebugUnitTest :app:assembleRelease`，并在真机验证熄屏计时、亮屏恢复、蓝牙断开与恢复以及在线锁屏通知。

## 许可

本仓库沿用上游项目的 GPL-3.0 许可。
