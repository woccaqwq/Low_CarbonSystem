# 测试类执行明细

由最终 Surefire XML 汇总。用例数扣除失败、错误、跳过后得通过数。时间为各测试类的记录值，含准备与清理，计时断言另见[系统测试](testing.md)。报告未附带本机绝对路径或 JVM 属性。

## 常规回归

| 测试类 | 通过 | 失败 | 错误 | 跳过 | 耗时 / 秒 |
| --- | ---: | ---: | ---: | ---: | ---: |
| acceptance.DataLayerAcceptanceTest | 3 | 0 | 0 | 0 | 1.8 |
| dao.impl.CategoryDaoImplTest | 12 | 0 | 0 | 0 | 1.707 |
| dao.impl.FavoriteDaoImplTest | 15 | 0 | 0 | 0 | 2.041 |
| dao.impl.FlowRecordDaoImplTest | 17 | 0 | 0 | 0 | 2.855 |
| dao.impl.ItemDaoImplTest | 20 | 0 | 0 | 0 | 2.385 |
| dao.impl.ItemModerationDaoTest | 8 | 0 | 0 | 0 | 1.543 |
| dao.impl.OperationLogDaoImplTest | 14 | 0 | 0 | 0 | 1.623 |
| dao.impl.ReviewDaoImplTest | 16 | 0 | 0 | 0 | 4.884 |
| dao.impl.StatDaoImplTest | 17 | 0 | 0 | 0 | 3.26 |
| dao.impl.SysConfigDaoImplTest | 17 | 0 | 0 | 0 | 1.782 |
| dao.impl.UserDaoImplTest | 15 | 0 | 0 | 0 | 2.052 |
| entity.FlowRecordTest | 6 | 0 | 0 | 0 | 0.009 |
| entity.ItemQueryTest | 4 | 0 | 0 | 0 | 0.009 |
| entity.ItemTest | 3 | 0 | 0 | 0 | 0.006 |
| entity.OperationLogTest | 3 | 0 | 0 | 0 | 0.007 |
| entity.PageResultTest | 3 | 0 | 0 | 0 | 0.005 |
| entity.ReviewTest | 4 | 0 | 0 | 0 | 0.011 |
| entity.SessionUserTest | 6 | 0 | 0 | 0 | 0.124 |
| entity.StatValuesTest | 3 | 0 | 0 | 0 | 0.006 |
| entity.SysConfigTest | 3 | 0 | 0 | 0 | 0.004 |
| entity.UserTest | 4 | 0 | 0 | 0 | 0.007 |
| exception.BusinessExceptionTest | 4 | 0 | 0 | 0 | 0.007 |
| exception.ErrorCodeTest | 3 | 0 | 0 | 0 | 0.002 |
| exception.ValidationExceptionTest | 5 | 0 | 0 | 0 | 0.017 |
| integration.DealConsistencyIntegrationTest | 3 | 0 | 0 | 0 | 2.8 |
| integration.Iteration3ServiceApiIntegrationTest | 5 | 0 | 0 | 0 | 5.074 |
| integration.ResourceCirculationIntegrationTest | 2 | 0 | 0 | 0 | 3.048 |
| integration.SessionIsolationIntegrationTest | 5 | 0 | 0 | 0 | 2.966 |
| service.FlowServiceTest | 6 | 0 | 0 | 0 | 1.952 |
| service.ItemServiceTest | 8 | 0 | 0 | 0 | 2.537 |
| service.ReviewServiceTest | 4 | 0 | 0 | 0 | 1.485 |
| service.StatAndAdminServiceTest | 5 | 0 | 0 | 0 | 2.121 |
| service.UserServiceTest | 6 | 0 | 0 | 0 | 2.243 |
| system.AccessControlMatrixTest | 5 | 0 | 0 | 0 | 4.114 |
| system.ConcurrencyInvariantTest | 4 | 0 | 0 | 0 | 2.951 |
| system.EndToEndScenarioTest | 6 | 0 | 0 | 0 | 6.744 |
| system.FinalDeliveryTest | 5 | 0 | 0 | 0 | 5.194 |
| ui.DesktopWorkflowTest | 7 | 0 | 0 | 0 | 10.31 |
| util.AppLoggerTest | 17 | 0 | 0 | 0 | 0.546 |
| util.CsvExporterTest | 16 | 0 | 0 | 0 | 0.655 |
| util.DBUtilTest | 24 | 0 | 0 | 0 | 3.024 |
| util.PasswordUtilTest | 15 | 0 | 0 | 0 | 0.93 |
| 合计 | 348 | 0 | 0 | 0 | — |

## 独立性能

| 测试类 | 通过 | 失败 | 错误 | 跳过 | 耗时 / 秒 |
| --- | ---: | ---: | ---: | ---: | ---: |
| system.ColdStartTest | 1 | 0 | 0 | 0 | 1.641 |
| system.PerformanceBaselineTest | 2 | 0 | 0 | 0 | 4.743 |
| 合计 | 3 | 0 | 0 | 0 | — |
