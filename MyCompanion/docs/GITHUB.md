# GitHub 维护

## 源码内容

模组源码位于[赤石科技](https://github.com/whyzy-dev/chishi-tech)仓库的 `MyCompanion/`，默认分支为 `main`。[原独立仓库](https://github.com/whyzy-dev/MyCompanion-unofficial)

`MyCompanion/` 包含两个独立平台工程、共同封面、脚本、技术文档和许可证。构建与发布检查在本地完成。

在 `MyCompanion/` 下运行以下命令导出源码压缩包。

```sh
python scripts/export-source.py
```

输出在 build/github，解压后可作为独立仓库使用。导出包含两个平台的 Gradle Wrapper JAR，不包含编译产物、依赖缓存、世界、日志、凭据或安装包。安装包应作为 GitHub Release 附件，独立于源码提交。

## 维护约定

- README 正文由作者维护，保留已填写内容；未填写的子目录 README 继续保留大纲。
- 自 1.0.1 起，原创代码使用本模组的 WTFPL v2 许可证。两版元数据、安装包和源码 JAR 中的 LICENSE 保持一致。
- NeoForge 官方模板许可保留在 NeoForge263/TEMPLATE_LICENSE.txt；该许可说明的是模板部分。
- Minecraft 游戏素材等第三方内容的范围以 README 说明为准。封面继续使用 branding 中用户提供的原图，不重绘或替换。

## 更新源码

克隆赤石科技仓库后，在 `MyCompanion/` 内修改源码并按 [BUILDING.md](BUILDING.md) 构建检查。回到仓库根目录后查看差异并提交该目录。

```sh
git diff -- MyCompanion
git add -- MyCompanion
git diff --cached -- MyCompanion
```

提交并推送前先同步远程分支。安装包、版本标签与 GitHub Release 可在需要发布新版本时单独处理。

## 本地验证

本仓库不配置自动工作流。使用 scripts/build-all.ps1 和 scripts/verify-releases.py 完成本地构建与发布包检查。导出的 SOURCE-MANIFEST.json 记录逐文件 SHA-256。

本次本地构建与源码整理的检查范围见 [仓库验证记录](validation/REPOSITORY.md)。
