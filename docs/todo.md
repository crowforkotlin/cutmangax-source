# 待办

已完成的功能见 [更新记录](../CHANGELOG.md)。

- 下次发布前用真实旧版脱敏数据库补充迁移样本，保留当前构造的账号冲突测试。
- 以真实新版本和未读公告验证升级提示、忽略版本及强制更新流程。
- 在英文系统下复核旧页面的长文本和窄屏布局，继续整理业务错误提示，用 TalkBack 验证阅读器、历史记录和备份操作。

## 依赖升级前的检查

- 保留 Android 6.0 支持期间，升级 Core、DataStore、Navigation、Compose、Material 3 和 Coil 前先核对 AAR 的最低系统要求。Core 1.20、DataStore 1.3、Navigation 2.10、Compose 1.13、Material 3 1.5 和 Coil 3.7 要求 API 24。部分 Compose 和 Coil 组件还需要编译平台 37.1。
- Kotlin 2.5.0 与当前 AGP 9.3.0 搭配时，D8 重写 Kotlin 元数据会报错。升级 AGP 后再一起验证 Kotlin 标准库、Compose 编译器和序列化插件，确认打包日志没有元数据异常。
