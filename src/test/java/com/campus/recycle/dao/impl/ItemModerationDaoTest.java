package com.campus.recycle.dao.impl;

import com.campus.recycle.dao.CategoryDao;
import com.campus.recycle.dao.ItemDao;
import com.campus.recycle.dao.OperationLogDao;
import com.campus.recycle.entity.Item;
import com.campus.recycle.entity.OperationLog;
import com.campus.recycle.entity.enums.ItemStatus;
import com.campus.recycle.exception.DataAccessException;
import com.campus.recycle.util.DBUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

class ItemModerationDaoTest {
    @TempDir Path directory;
    private DBUtil database;
    private ItemDao items;
    private CategoryDao categories;

    @BeforeEach
    void setUp() {
        database = DBUtil.forPath(directory.resolve("moderation.db"));
        items = new ItemDaoImpl(database);
        categories = new CategoryDaoImpl(database);
    }

    @Test
    void storesReasonForOwnerOnlyAndCanReplaceReasonForAnOffShelfItem() {
        assertTrue(items.findOfflineReasonForOwner(5, 2).isEmpty());
        assertEquals(1, items.offlineWithReason(1, "需要补充物品说明"));
        assertEquals(ItemStatus.OFF_SHELF, items.findById(1).orElseThrow().getStatus());
        assertEquals("需要补充物品说明", items.findOfflineReasonForOwner(1, 2).orElseThrow());
        assertTrue(items.findOfflineReasonForOwner(1, 3).isEmpty());
        assertTrue(items.findOfflineReasonForOwner(9999, 2).isEmpty());

        assertEquals(1, items.offlineWithReason(1, "补充取件信息"));
        assertEquals("补充取件信息", items.findOfflineReasonForOwner(1, 2).orElseThrow());
    }

    @Test
    void cannotModerateFlowedOrMissingItems() {
        assertEquals(0, items.offlineWithReason(4, "已流转物品"));
        assertEquals(ItemStatus.FLOWED, items.findById(4).orElseThrow().getStatus());
        assertTrue(items.findOfflineReasonForOwner(4, 3).isEmpty());
        assertEquals(0, items.offlineWithReason(9999, "无此物品"));
    }

    @Test
    void hidesStoredReasonWhenItemIsOnSale() throws SQLException {
        try (Connection connection = database.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE item SET offline_reason='遗留原因' WHERE item_id=1");
        }
        assertTrue(items.findOfflineReasonForOwner(1, 2).isEmpty());
    }

    @Test
    void requiresPositiveIdAndNonblankReasonOfAtMost200CodePoints() {
        assertThrows(IllegalArgumentException.class, () -> items.offlineWithReason(0, "原因"));
        assertThrows(IllegalArgumentException.class, () -> items.offlineWithReason(-1, "原因"));
        assertThrows(IllegalArgumentException.class, () -> items.offlineWithReason(1, null));
        assertThrows(IllegalArgumentException.class, () -> items.offlineWithReason(1, " \t　"));
        assertThrows(IllegalArgumentException.class, () -> items.offlineWithReason(1, "说明\0文本"));
        assertThrows(IllegalArgumentException.class, () -> items.offlineWithReason(1, "🌱".repeat(201)));
        assertEquals(1, items.offlineWithReason(1, "🌱".repeat(200)));
        assertEquals("🌱".repeat(200), items.findOfflineReasonForOwner(1, 2).orElseThrow());
    }

    @Test
    void clearsReasonWhenLeavingOffShelfStatus() {
        for (ItemStatus next : new ItemStatus[] {ItemStatus.ON_SALE, ItemStatus.FLOWED}) {
            assertEquals(1, items.offlineWithReason(1, "修改前的原因"));
            assertEquals(1, items.updateStatus(1, ItemStatus.OFF_SHELF));
            assertTrue(items.findOfflineReasonForOwner(1, 2).isPresent());

            assertEquals(1, items.updateStatus(1, next));
            assertTrue(items.findOfflineReasonForOwner(1, 2).isEmpty());
            assertEquals(1, items.updateStatus(1, ItemStatus.OFF_SHELF));
            assertTrue(items.findOfflineReasonForOwner(1, 2).isEmpty());
        }
    }

    @Test
    void rollsBackReasonStatusAndLogTogetherWithoutLeakingUncommittedWrites() throws SQLException {
        OperationLogDao logs = new OperationLogDaoImpl(database);
        int logId;
        try (Connection connection = database.getConnection()) {
            connection.setAutoCommit(false);
            assertEquals(1, items.offlineWithReason(connection, 1, "测试下架原因"));
            logId = logs.insert(connection, new OperationLog(1, "OFFLINE_ITEM", "itemId=1"));
            assertTrue(logs.findById(connection, logId).isPresent());
            assertEquals("测试下架原因", items.findOfflineReasonForOwner(connection, 1, 2).orElseThrow());
            assertTrue(items.findOfflineReasonForOwner(connection, 1, 3).isEmpty());
            assertTrue(items.findOfflineReasonForOwner(1, 2).isEmpty());
            assertEquals(ItemStatus.ON_SALE, items.findById(1).orElseThrow().getStatus());
            assertTrue(logs.findById(logId).isEmpty());
            assertFalse(connection.getAutoCommit());
            connection.rollback();
        }
        assertTrue(items.findOfflineReasonForOwner(1, 2).isEmpty());
        assertEquals(ItemStatus.ON_SALE, items.findById(1).orElseThrow().getStatus());
        assertTrue(logs.findById(logId).isEmpty());
    }

    @Test
    void rejectsNewAssignmentsToDisabledCategoriesButPreservesExistingAssignments() {
        categories.updateEnabled(1, false);
        categories.updateEnabled(21, false);

        Item input = new Item();
        input.setOwnerId(2);
        input.setTitle("新物品");
        for (int unavailable : new int[] {1, 11, 21}) {
            input.setCategoryId(unavailable);
            assertThrows(DataAccessException.class, () -> items.insert(input));
        }

        Item existing = items.findById(1).orElseThrow();
        assertEquals(11, existing.getCategoryId());
        existing.setTitle("停用后仍可编辑");
        assertEquals(1, items.update(existing));
        existing.setCategoryId(21);
        assertThrows(DataAccessException.class, () -> items.update(existing));
        assertEquals(11, items.findById(1).orElseThrow().getCategoryId());

        existing.setCategoryId(null);
        assertEquals(1, items.update(existing));
        assertNull(items.findById(1).orElseThrow().getCategoryId());
        input.setCategoryId(null);
        assertNull(items.findById(items.insert(input)).orElseThrow().getCategoryId());

        categories.updateEnabled(1, true);
        input.setCategoryId(11);
        assertEquals(11, items.findById(items.insert(input)).orElseThrow().getCategoryId());
    }

    @Test
    void enforcesCategoryAvailabilityForDirectSqlAssignments() throws SQLException {
        categories.updateEnabled(1, false);
        try (Connection connection = database.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys=OFF");
            assertThrows(SQLException.class,
                    () -> statement.executeUpdate("INSERT INTO item(owner_id,category_id,title) VALUES (2,11,'新物品')"));
            assertThrows(SQLException.class,
                    () -> statement.executeUpdate("UPDATE item SET category_id=11 WHERE item_id=2"));
            statement.executeUpdate("UPDATE item SET category_id=11 WHERE item_id=1");
            assertEquals(11, items.findById(connection, 1).orElseThrow().getCategoryId());
        }
    }
}
