# Dex Editor Plus 可增加功能研究报告

分支：`research/dex-editor-features`（基于 `hubowey/MP-Manager` main `608c6d2`）
日期：2026-12-26

## 一、研究范围与依据

从代码实测（非文档推测）出发，盘点了 `app/src/main/java/modder/hub/dexeditor/` 全部 55 个源码文件、菜单/布局/字符串资源，以及流程图相关实现：

| 对象 | 现状 |
| --- | --- |
| `ClassInSmali.java` | 仅持有 `className` + `Map<String, Method> methodDict`，按行调用 `addMethodIns` 累积指令，无字段模型 |
| `Method.java` | `List<Instruction> instructions` + `labelDict` + `jumpToLabelDict`，无 invoke 目标解析 |
| `DrawFlowDiagram.java` | 每个方法独立生成 `digraph G{ start -> node_<line> … }`；按顺序、条件跳转、goto 连边；`return` 节点黄色 |
| `GraphFragment.java` | `WebView` + `assets/viz-standalone.js` 渲染 SVG，仅接收现成 DOT 字符串；左上角长按可复制 title/className/`Lxxx;`/Locate；右上导出 PNG |
| `GraphImageExporter.java` | SVG → Bitmap，长边上限 2400px |
| `SmaliMethodFieldListFragment.java` | 菜单项 7「View flowchart」→ `new DrawFlowDiagram(smaliFilePath, methods)` → `drawMethodFlowDiagram(method)`，受导航偏好 `nav_method_view_flowchart` 控制 |
| `dex_editor_main_menu.xml` | 仅 Compile + More（Switch to Java mode / Preferences / Exit），无任何图级入口 |

结论：当前流程图是**纯单方法 CFG 查看器**，图不可交互（除 WebView 自带缩放）、不可标注分支条件、无跨方法关系。

## 二、对原始问题的答复

> 能否在菜单栏查看整个活动的流程图，并支持拖拽改变流程图顺序？

拆成两半回答，因为二者可行性完全不同：

**1）活动级全流程图：可以做，属中等成本高价值项。**
实现路径：新增 `InvokeResolver`，从每个方法的指令里提取 `invoke-virtual/static/direct/interface` 的 `Lpkg/Cls;->name(sig)` 目标，若目标落在同一个 `ClassInSmali` 内，则作为方法间边；`DrawFlowDiagram` 增加 `drawClassDiagram()`，把每个方法输出为一个 `subgraph cluster_<method>`，方法间用跨 cluster 边连接，入口方法（`onCreate`/`onResume`/`onClick` 等 Android 生命周期与回调命名）加粗标记。入口从主菜单 `dex_editor_main_menu.xml` 加一项「Class call graph」即可，不必改动方法列表菜单（现有菜单已很拥挤）。

**2）拖拽改变流程图顺序：不建议做，技术上也不成立。**
smali 是顺序指令流，指令顺序即语义；图中节点顺序等于行号顺序，拖动重排等于改写字节码，会破坏寄存器分配、`label`/跳转偏移和 `try-catch` 区间——这不是「可视化编辑」，而是「无校验的字节码改写」，必然产生打不开的 dex。若本意是**视觉上更好读**，正确落点是「拖拽仅改布局、不改顺序」，而 `viz-standalone.js` 渲染的是静态 SVG，不支持节点拖拽，要做得换 dagre-d3 / cytoscape 一类渲染器，包体与 WebView 性能回归风险都偏高。推荐替代方案：节点点击聚焦 + 分支折叠（见 P1-3），收益接近、成本低一个数量级。

## 三、候选功能评分

评分：收益 / 成本 / 回归风险（低=好）。全部为只读分析类功能，不触碰 dex 写入路径，回归面天然较小。

| 优先级 | 功能 | 收益 | 成本 | 回归风险 | 主要落点 |
| --- | --- | --- | --- | --- | --- |
| P0-1 | 图节点点击回跳 smali 对应行 | 高 | 低 | 低 | `GraphFragment`（WebView JS 桥）+ `DexEditorActivity` 现有跳行能力 |
| P0-2 | 条件边标注 true/false 与判断寄存器 | 高 | 低 | 低 | `DrawFlowDiagram.drawMethodFlowDiagram` 边属性 `label` |
| P0-3 | 导出 SVG（保留矢量） | 中 | 极低 | 低 | `GraphFragment.exportPng` 旁加分支纯文本写出 |
| P0-4 | 图内查找/高亮指令文本 | 中 | 低 | 低 | WebView 内 JS 高亮，无需改 Java |
| P1-1 | 类级/活动级方法调用总图 | 高 | 中 | 中 | 新增 `InvokeResolver` + `drawClassDiagram` + 主菜单入口 |
| P1-2 | 调用链图化（复用 `trace_method_callers`） | 高 | 中 | 中 | `DexUsageHelper` 结果转 DOT，复用 `GraphFragment` |
| P1-3 | 分支折叠 / 节点聚焦（替代拖拽） | 中高 | 中 | 中 | `DrawFlowDiagram` 生成折叠态 DOT，多份 DOT 按需切换 |
| P2-1 | DOT 布局切换（LR/TB、紧凑模式） | 中 | 低 | 低 | `GraphFragment` 工具栏加切换，重新渲染 DOT |
| P2-2 | dex 差异对比增加方法级结构高亮 | 中 | 中 | 中 | `menu_compare_dex_diff` 流程 + 复用图视图 |

## 四、推荐落地顺序

**第一批（P0，一次提交可完成，只改 3 个文件）**
1. `DrawFlowDiagram`：条件跳转边加 `label="true"/"false"`，并把判断用的寄存器/比较指令写进节点或边 tooltip；`return` 之外再给 `throw` 独立配色。
2. `GraphFragment`：新增 `WebViewClient` + `@JavascriptInterface` 桥，节点点击回传行号，通过回调让 `DexEditorActivity` 定位到 smali 行；同时加一个 `exportSvg()`（直接把 `#graph svg` 的 outerHTML 写文件分享）。
3. WebView 内加搜索框高亮（纯 JS，不必动 Java）。
以上不新增菜单项、不改布局结构，回归面最小。

**第二批（P1，逐个独立提交）**
4. `InvokeResolver` + `drawClassDiagram()` + 主菜单「Class call graph」，并对节点数设上限（建议 120 节点/方法 40 节点以上时提示先筛选），避免大图卡住 WebView。
5. 调用链图化：把现有 `trace_method_callers` 的文本结果升级为可点击树图。

**不建议做**
- 拖拽改流程图顺序（语义不成立）。
- 替换 `viz-standalone.js` 为重型交互图库（回归与包体风险不划算）。
- 在方法列表菜单继续加项（已有 7+ 项，再加会牺牲可发现性；新入口一律走主菜单或长按二级菜单）。

## 五、需要真机验证的点

本地无 JDK/Android SDK/gradle，本报告为静态代码分析结论，未编译、未真机运行。落地时需实测：WebView JS 桥在低端机上的点击响应、大图（>200 节点）渲染耗时、SVG 导出在超长方法下的文件体积。
