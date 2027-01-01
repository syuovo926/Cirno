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

## 主要改动

- 离线深度睡眠：熄屏、Wi-Fi 与移动数据均关闭且无活动通话后开始计时；亮屏后退出并恢复状态。
- 深睡蓝牙：进入离线深睡时关闭蓝牙，退出时仅恢复由 Cirno 接管的蓝牙状态。
- 深睡配置与界面：保留开关、延迟、蓝牙选项和按应用设置的深睡白名单，Material 与 Miuix 两套界面均有入口。
- 配置兼容：支持热更新、单字段写入和已有配置迁移。
- 关闭应用内更新检查，避免定制版被上游更新覆盖。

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
