# core-player —— 播放器（规划）

## 职责

- 播放内核封装（播放、暂停、进度、队列、音量）；
- 播放状态机与状态暴露；
- 与适配器（音源）和数据层（队列/收藏）的协作契约。

## 当前状态

规划阶段：仅预留目录与构建文件，不含任何播放实现。

## 目录预留

```
core-player/src/main/kotlin/       # 播放内核（待任务书下发）
core-player/src/test/kotlin/       # 状态机单元测试
core-player/src/androidTest/kotlin/ # 仪器测试
```
