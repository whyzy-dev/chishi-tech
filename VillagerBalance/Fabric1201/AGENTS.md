# 独立模组开发约定

- 此工程属于 villager_balance，不要修改其他模组或将玩法代码写入公用工具目录。
- 用 `./scripts/gradle.ps1` 或 Gradle Wrapper 构建，修改完成运行 build 并检查退出码。
- Minecraft / Loader / Java 版本固定在本工程，查阅本版本 API；共用代码不可加载客户端类。
- 模组 ID、入口、资源命名空间与注册一致。区分构建和实际游戏验证，不自动接受 EULA。
