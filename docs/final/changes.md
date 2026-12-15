# 交付分支相对 865b0e4 的修改清单

对照主线 `865b0e4`。包含 Git 工作区修改和新增文件。生成的 target、成品目录、压缩包与临时库不在源码变更中。Word 测试报告的更名和正文勘误合并说明。

## 交付文档与图册

- 修改 `README.md`
- 修改 `docs/design/iteration34/README.md`
- 修改 `docs/design/iteration34/dao-api.md`
- 修改 `docs/design/iteration34/desktop-integration.md`
- 修改 `docs/design/iteration34/entity-fields.md`
- 修改 `docs/design/iteration34/interface-changes.md`
- 修改 `docs/development/iteration34-data-handoff.md`
- 修改 `docs/development/iteration34-member3-delivery.md`
- 修改 `docs/development/iteration4-member2-refactoring.md`
- 修改 `docs/development/iteration4-system-test-report.md`
- 新增 `docs/final/README.md`
- 新增 `docs/final/acceptance.md`
- 新增 `docs/final/changes.md`
- 新增 `docs/final/history.md`
- 新增 `docs/final/results.md`
- 新增 `docs/final/review.md`
- 新增 `docs/final/screens.md`
- 新增 `docs/final/testing.md`
- 修改 `文本文档/05_迭代3_系统设计说明书.docx`
- 从 05_迭代4_系统测试报告.docx 更名并修订 `文本文档/06_迭代4_系统测试报告.docx`

## 构建及启动

- 修改 `pom.xml`
- 修改 `run-desktop.cmd`

## 界面、应用门面与运行日志

- 修改 `src/main/java/com/campus/recycle/Main.java`
- 修改 `src/main/java/com/campus/recycle/application/ApplicationFacade.java`
- 修改 `src/main/java/com/campus/recycle/ui/AdminPage.java`
- 修改 `src/main/java/com/campus/recycle/ui/Desktop.java`
- 修改 `src/main/java/com/campus/recycle/ui/FlowPage.java`
- 修改 `src/main/java/com/campus/recycle/ui/ItemsPage.java`
- 修改 `src/main/java/com/campus/recycle/ui/ReportPage.java`
- 修改 `src/main/java/com/campus/recycle/ui/Ui.java`
- 新增 `src/main/java/com/campus/recycle/util/RuntimeLog.java`

## 数据与业务规则

- 修改 `src/main/java/com/campus/recycle/dao/ActivityRankDao.java`
- 修改 `src/main/java/com/campus/recycle/dao/ItemDao.java`
- 修改 `src/main/java/com/campus/recycle/dao/StatDao.java`
- 修改 `src/main/java/com/campus/recycle/dao/impl/ActivityRankDaoImpl.java`
- 修改 `src/main/java/com/campus/recycle/dao/impl/ItemDaoImpl.java`
- 修改 `src/main/java/com/campus/recycle/dao/impl/StatDaoImpl.java`
- 修改 `src/main/java/com/campus/recycle/dao/impl/StatSql.java`
- 修改 `src/main/java/com/campus/recycle/entity/ItemForm.java`
- 修改 `src/main/java/com/campus/recycle/entity/StatReport.java`
- 修改 `src/main/java/com/campus/recycle/exception/ErrorCode.java`
- 修改 `src/main/java/com/campus/recycle/service/StatService.java`
- 修改 `src/main/java/com/campus/recycle/service/impl/CategoryServiceImpl.java`
- 修改 `src/main/java/com/campus/recycle/service/impl/FlowServiceImpl.java`
- 修改 `src/main/java/com/campus/recycle/service/impl/ItemServiceImpl.java`
- 修改 `src/main/java/com/campus/recycle/service/impl/ReviewEligibility.java`
- 修改 `src/main/java/com/campus/recycle/service/impl/ReviewServiceImpl.java`
- 修改 `src/main/java/com/campus/recycle/service/impl/StatReportCsv.java`
- 修改 `src/main/java/com/campus/recycle/service/impl/StatServiceImpl.java`
- 修改 `src/main/java/com/campus/recycle/service/impl/UserServiceImpl.java`
- 修改 `src/main/java/com/campus/recycle/service/support/Guards.java`

## 测试与夹具

- 修改 `src/test/java/com/campus/recycle/integration/IntegrationFixture.java`
- 修改 `src/test/java/com/campus/recycle/integration/Iteration3ServiceApiIntegrationTest.java`
- 修改 `src/test/java/com/campus/recycle/service/ItemServiceTest.java`
- 修改 `src/test/java/com/campus/recycle/service/StatAndAdminServiceTest.java`
- 新增 `src/test/java/com/campus/recycle/system/ColdStartTest.java`
- 修改 `src/test/java/com/campus/recycle/system/ConcurrencyInvariantTest.java`
- 修改 `src/test/java/com/campus/recycle/system/EndToEndScenarioTest.java`
- 新增 `src/test/java/com/campus/recycle/system/FinalDeliveryTest.java`
- 修改 `src/test/java/com/campus/recycle/system/PerformanceBaselineTest.java`
- 修改 `src/test/java/com/campus/recycle/system/SystemTestFixture.java`
- 修改 `src/test/java/com/campus/recycle/ui/DesktopWorkflowTest.java`
- 新增 `src/test/java/com/campus/recycle/ui/SwingTestSupport.java`

另新增两组共 36 张截图，位于 `docs/final/screens/1366x768` 和 `docs/final/screens/1920x1080`。参见[逐图清单](screens.md)。
