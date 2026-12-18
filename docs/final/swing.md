# 低碳校园 Swing 界面更新与复测

2026-12-16，在 `64d93ed` 基础上更新桌面展示层。启动入口仍为 `com.campus.recycle.Main`。样板顶部的场景切换条仅供预览，桌面应用使用角色导航，查询与操作接入现有的 `ApplicationFacade`。

![物品大厅多行卡片](screens/1366x768/22-多行物品大厅.png)

图中附加物品由测试在临时库发布。首次使用空库时，程序仍读取原有初始化脚本。插画由物品名称和分类匹配，不能代替实拍图。

## 页面与操作

| 位置 | 如何操作 | 需要核对的结果 |
| --- | --- | --- |
| 登录与注册 | 注册填用户名、昵称和密码。左下角齿轮可改密、刷新信用或确认退出 | 切换账号后重新创建页面，学生看不到后台入口 |
| 物品大厅 | Ctrl+F 聚焦检索，展开“筛选”，设置分类、交易方式、状态和价格。点“查询”应用条件 | 查询从第 1 页开始，每页最多 20 条。常用一级分类有快捷按钮，完整选项在下拉框 |
| 详情与收藏 | 点击标题或插画查看详情，点心形图标切换收藏。打开他人的在架物品详情可发起意向 | 单独切换卡片与列表不调用详情，不增加浏览量。零参考价交换显示“交换” |
| 我的物品 | 发布、编辑、下架，点击物品查看详情及违规下架原因 | 表单输入错误显示红色提示，修正后可再次提交。已有停用分类仅在原物品编辑时保留 |
| 流转与评价 | 按状态和方向检索，卡片显示对应动作。列表保留完整的时间、双方及留言字段 | 待确认记录由发布人确认成交。取消需原因，评价前继续检查期限与重复评价 |
| 后台管理 | 管理员从侧栏进入五个管理页面，点“返回集市”回到大厅 | 启停与删除均需确认。日志显示中文动作，原始代码可在详情核对 |
| 统计与导出 | 选择个人或平台统计，日期允许单边或全部留空。点“生成报表”，再选择未占用的 CSV 文件名 | 日期改变后导出不可用，须重新生成。使用原生文件选择器，保留导出授权和覆盖保护 |

## 图表口径

概览展示在架物品、成交数量、信用或用户数及估算减排。趋势预览取报表末尾至多六个月。月度成交图保留报表中的所有月份，超出窗口时可横向滚动。环图按分类成交笔数从高到低显示，超过五类时将第五类及后续分类合并为“其他”。完整结果见分类明细。

个人成交笔数包含本人作为意向方的交易，个人已流转物品只统计自己发布的物品。两者可以不同。减排估算、节约估算和活跃排行继续使用[原有统计口径](README.md)。

## 维护说明

- [Theme.java](../../src/main/java/com/campus/recycle/ui/Theme.java) 定义颜色、字号、图标着色和插画匹配。[AccessPanel.java](../../src/main/java/com/campus/recycle/ui/AccessPanel.java) 管理登录与注册布局。
- [Ui.java](../../src/main/java/com/campus/recycle/ui/Ui.java) 复用表格、表单、滚动容器与分页。[Desktop.java](../../src/main/java/com/campus/recycle/ui/Desktop.java) 负责导航、账号菜单和后台任务。
- [ItemsPage.java](../../src/main/java/com/campus/recycle/ui/ItemsPage.java) 复用同一页查询结果渲染卡片和表格。大厅通过现有收藏接口逐项读取当前页的收藏状态，最多 20 项。检索性能测试测量的是服务调用，未包含卡片渲染和这些额外读取。
- [FlowPage.java](../../src/main/java/com/campus/recycle/ui/FlowPage.java)、[AdminPage.java](../../src/main/java/com/campus/recycle/ui/AdminPage.java) 和 [ReportPage.java](../../src/main/java/com/campus/recycle/ui/ReportPage.java) 分别处理流转、管理页面装配和统计展示。业务服务、实体、DAO、事务及数据库结构保持不变。
- [项目资源](../../src/main/resources/ui) 包含来自 HTML 样板的校园插画、标志及 8 类物品图，另补充充电器图。图标使用 Lucide，[许可随包附带](../../src/main/resources/ui/Lucide-LICENSE.txt)。FlatLaf 3.6.1 由 Maven 引入，打包后与 SQLite JDBC、SQL 脚本和图片一起随 JAR 分发。

## 本地验证

本机使用 Windows 11、JDK 26、Maven 3.9.11，编译目标 Java 17。常规测试 349 项通过，其中桌面测试 8 项，包括 6 项真实窗口工作流和 2 项输入校验。大窗口复跑这 8 项时同时运行 3 项独立性能用例，全部通过。重复执行的桌面测试不计入新增用例数。

| 复测项目 | 本次观察 |
| --- | --- |
| 物品卡片与列表 | 同一条件切换视图能找到同一件物品。心形按钮收藏及取消生效。浏览量只在打开详情时增加 |
| 窄窗口 | 860×570 下检查“查询”“发起意向”“下一页”和收藏操作的完整可见区域 |
| 可执行 JAR | 全新 JVM 与临时工作目录，从启动至登录就绪约 2.07 秒，初始化临时数据库 |
| 万条物品 | 关键词首页和第 400 页合计约 112 毫秒，全平台报表约 89 毫秒 |
| 5000 条物品 | 无条件首页约 35 毫秒，平台报表约 36 毫秒 |

以上时间为本机单次运行结果。两组截图分别设置窗口为 1366×768 与 1920×1080，另测 860×570。窗口测试不修改用户数据。

可在有图形桌面的 JDK 17+ 环境中复测。运行性能场景前需先打包。

```powershell
mvn verify "-DofflineCoverage=true"
mvn test "-DofflineCoverage=true" "-Dtest=DesktopWorkflowTest" "-Dcapture.dir=target/ui-1366" "-Dcapture.width=1366" "-Dcapture.height=768"
mvn test "-DofflineCoverage=true" "-Dtest=DesktopWorkflowTest,ColdStartTest,PerformanceBaselineTest" "-Dexcluded.groups=none" "-Dcapture.dir=target/ui-1920" "-Dcapture.width=1920" "-Dcapture.height=1080"
```

### 中文路径下的覆盖率复测

本机默认 JaCoCo 代理参数包含中文绝对路径。JDK 26 与本机编码组合导致输出位置异常，默认报告可能读到历史数据。下列命令使用同一版本的代理，改用相对路径重新采集。先执行过一次普通 Maven 构建以缓存插件和代理，若使用自定义 Maven 本地仓库，须相应调整复制源。

```powershell
Copy-Item -LiteralPath "$env:USERPROFILE\.m2\repository\org\jacoco\org.jacoco.agent\0.8.14\org.jacoco.agent-0.8.14-runtime.jar" -Destination target/ui-jacocoagent.jar
mvn test org.jacoco:jacoco-maven-plugin:0.8.14:report "-DofflineCoverage=true" "-DargLine=-javaagent:target/ui-jacocoagent.jar=destfile=target/jacoco.exec,append=false"
```

报告位于 `target/site/jacoco/index.html`。本次重新采集 349 项常规测试，JaCoCo 分析 144 个类。全项目覆盖 3926 / 4222 行（92.99%），其中 `com.campus.recycle.ui` 覆盖 1522 / 1628 行（93.49%）。独立性能复测不并入该报告。

[两组界面截图](screens.md)　[分角色操作](README.md)　[历史系统测试报告](testing.md)
