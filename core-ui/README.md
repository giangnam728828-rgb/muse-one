# core-ui —— UI 基础模块

## 职责

- MUSE ONE Compose 主题（Crystal Frost Glass + Emerald Green）；
- 设计 Token：颜色、圆角、间距、字体层级与磨砂玻璃参数；
- 通用 UI 组件（`MuseGlassCard`、`CrystalFrostBackground`）。

## 当前状态

已建立首版 Material 3 Light/Dark 主题与统一 Token，页面通过 `MaterialTheme` 引用，不硬编码颜色。
不包含导航控制器，不包含业务逻辑，不引入额外大型 UI 第三方库。

## 目录结构

```
core-ui/src/main/kotlin/com/giangnam728828/museone/coreui/
├── theme/MuseColors.kt       # Light/Dark Material 3 ColorScheme
├── theme/MuseTokens.kt       # 间距/圆角/字体/玻璃参数
├── theme/MuseTheme.kt        # MuseTheme 组合入口
├── component/MuseGlassCard.kt
└── component/CrystalFrostBackground.kt
```
