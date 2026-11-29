# 岱宗盒子 · 计算器插件

给 [岱宗盒子](https://github.com/xjtu-dzhz/dzhz) 做的计算器，dex 型插件。界面用宿主提供的
`UiNode` 树描述，由盒子自己渲染，插件不带任何 UI 库。

对齐 MIUI 计算器的第一个分页：**标准计算 + 科学计算 + 历史记录**（换算、房贷、个税不在范围内）。

## 功能

- 标准键盘：四则、除以 100（`÷100`）、正负号、退格、AC
- 科学键盘：`sin cos tan / asin acos atan`、`ln log`、`√ ∛`、`x² x³ xʸ`、`1/x`、`n!`、`π e`、括号
- 角度制 / 弧度制切换，`2nd` 切反函数
- 记忆键 `MC MR M+ M-`
- 历史记录：每按一次 `=` 记一条，最多 100 条，存在插件自己的目录里，点一条可以放回计算器（旧版记录保留，点击回填原结果）
- 小岱工具 `calc` 使用同一个计算内核：必填 `expression`，可选 `angle`（`deg` 角度制 / `rad` 弧度制 / `auto` 跟随界面开关，默认 `auto`）。结果统一注明这次采用的角度模式（`sin(30) = 0.5（角度制）`）。安装后在插件详情页开启「允许小岱调用」。声明和校验规则见[宿主插件文档](https://github.com/xjtu-dzhz/dzhz/blob/dev/docs/plugins.md)。

## 计算内核

使用 [EvalEx 3.8.0](https://github.com/ezylang/EvalEx/tree/3.8.0)（Apache-2.0），通过 Gradle 引入；许可证见 [extra/licenses/EvalEx.txt](extra/licenses/EvalEx.txt)，随插件包分发。

键盘和小岱直接使用 EvalEx 表达式，不再维护自研词法分析、语法树或求值器。仅开放数学运算符、数学函数和 PI、E 常量，不支持字符串、逻辑比较或日期运算。常用函数为 `LOG`（自然对数）、`LOG10`（常用对数）、`SQRT`、`FACT`、`SIN` 等。幂、平方根和立方根调用 [big-math 2.3.2](https://github.com/eobermuhlner/big-math/tree/v2.3.2)（MIT，[许可证](extra/licenses/big-math.txt)），避免 EvalEx 负指数的精度问题及 Double 下溢。角度切换使用 EvalEx 自带的角度/弧度函数，保留正切定义域检查。阶乘限制为 0–1000 的整数；幂指数绝对值限制为 10000，幂和开根运算的输入量级也有限制。

百分比键改为 ÷100；表达式里的 `%` 是取余。平方、立方、阶乘、倒数、取负和 ÷100 按键作用于整条当前表达式，并将完整结果分组，方便继续计算。小岱直接使用 `FACT(5)`、`100*1.1` 等标准表达式。旧版历史不重新解释，点击只回填原结果。

## 结构

```
plugin/src/main/java/top/dzhz/plugin/calculator/
├── CalcPlugin.kt      入口（PluginEntry / Plugin）
├── CalcEngine.kt      EvalEx 配置、调用与数字格式化
├── CalcState.kt       键盘输入状态机
├── CalcStore.kt       页面之间共享的状态
├── HistoryStore.kt    历史记录（JSON，落在 dataDir）
├── CalcTool.kt        小岱工具
└── pages/
    ├── CalcPage.kt    计算器页面（界面树全在这里拼）
    └── HistoryPage.kt 历史记录页面
```

`plugin-api/` 是宿主 `plugin/api` 的副本，构建时自动拉取，**不要在这里改**。

## 构建

产物的签名私钥是 org 公用的那把（`PLUGIN_SIGNING_KEY` secret），别换，换了盒子会拒装更新。

```bash
# 本地（需要 JDK 21 + Android SDK 37）
./gradlew :plugin:testDebugUnitTest   # 内核自测：对数底数、角度制、阶乘这些
./gradlew :plugin:assembleDebug

# 打成能装进盒子的 zip
python3 package.py plugin/build/outputs/apk/debug/plugin-debug.apk

# 发版：GitHub Actions → Run workflow，填版本号
```

装进盒子：把 `dzhz.calc-<版本>.zip` 传到手机上，插件页右上角设置 → 从文件安装插件。
