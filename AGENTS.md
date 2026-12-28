# CutmangaX 协作入口

- 技术路由与约束：[SKILL.md](.agents/skills/cutmangax/SKILL.md)
- 构建、校验、提交与发版：[maintenance.md](docs/maintenance.md)
- 按需参考：[project-layout.md](.agents/skills/cutmangax/references/project-layout.md)、[api-contract.md](.agents/skills/cutmangax/references/api-contract.md)、[native-build.md](.agents/skills/cutmangax/references/native-build.md)、[comment-style.md](.agents/skills/cutmangax/references/comment-style.md)、[config-pipeline.md](.agents/skills/cutmangax/references/config-pipeline.md)、[qq-trigger.md](.agents/skills/cutmangax/references/qq-trigger.md)
- 专项文档：[signing.md](docs/signing.md)、[remote-config.md](docs/remote-config.md)、[todo.md](docs/todo.md)

## 本地补充

可选先读 Git 忽略的 `.toolchain/local-maintenance/` 下与当前文档同相对路径的本机补充。补充只取工具链、交付和环境差异；陈旧快照不得覆盖当前规则，严禁上传、提交或粘贴其中的私有内容。

## 工作方式

- 一次只做一个功能，最小改动；应用改动并构建后等待实机反馈，不使用模拟器。
- 汇报分“实现”和“校验”两部分，列出退出码、未测项与产物绝对路径；测试不升版本。
- 无明确授权不提交、推送、发布或外发；不修改署名。
- 中文技术注释只写理由，禁止出现外部项目名。
- 统一使用 UTF-8 无 BOM、LF；提交前运行 `ktlintCheck`。
