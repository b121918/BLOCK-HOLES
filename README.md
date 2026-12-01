# TACZ Block holes

## Minecraft 1.20.1 Forge 移植

使用 Java 17 和 Forge 47.x。测试环境为 Forge 47.4.29、Java 21 与 TaCZ 1.2.0-hotfix，也在 Forge 47.4.22 下验证了 TaCZ 1.1.7-hotfix2 和 1.1.8-hotfix 的弹道。

客户端和服务端均需安装 TaCZ Forge 版及本模组。移植版包含体素弹孔、弹道穿透、碎片和跳弹。此分支暂未适配 TaCZ Tweaks 和 Steve's Army。

构建需要 JDK 17 和本地的 TaCZ Forge JAR。在 Windows PowerShell 中运行：

```powershell
.\gradlew.bat build '-PtaczJar=C:/path/to/tacz-forge-1.20.1-1.2.0-hotfix.jar'
```

构建产物位于 build/libs/，TaCZ 需要单独安装。

## 原版 1.21.1 NeoForge

编译使用gpt astra
Minecraft 1.21.1 的 NeoForge 模组.TaCZ 子弹可以在方块上留下局部磨损，打穿时产生可见孔洞.子弹可以穿过弹孔.
##<img width="856" height="512" alt="屏幕截图 2026-11-29 191009" src="https://github.com/user-attachments/assets/8fee4a3d-5740-4336-8da8-61dada4b09b4" />
##<img width="856" height="512" alt="屏幕截图 2026-11-29 191034" src="https://github.com/user-attachments/assets/d438664c-93e7-49ef-a53a-606b27fefcdb" />
##<img width="856" height="512" alt="屏幕截图 2026-11-29 191118" src="https://github.com/user-attachments/assets/8034ede4-fdf7-4e8c-91c0-3fc0a7ab32bc" />
