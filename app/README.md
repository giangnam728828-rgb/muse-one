# app —— 应用壳模块

## 职责

- Android 应用入口与导航壳（按产品方向装配各核心模块）；
- 依赖装配与模块间连线；
- 应用级配置（applicationId、SDK 版本、版本号）。

## 当前状态

初始化骨架：仅构建文件与空 AndroidManifest。
不声明功能权限，不包含任何 UI 实现——功能组件待主管 AI 下发任务书后按需添加。

## 目录预留

```
app/src/main/kotlin/            # 入口与导航壳（待任务书下发）
app/src/test/kotlin/            # 单元测试
app/src/androidTest/kotlin/     # 仪器测试
```
