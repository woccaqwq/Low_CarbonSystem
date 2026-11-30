-- 版本 2：分类启停和物品下架原因。DatabaseInitializer 管理事务与 user_version。
ALTER TABLE category ADD COLUMN enabled INTEGER NOT NULL DEFAULT 1 CHECK (enabled IN (0, 1));

-- 空白字符与 Java Character.isWhitespace 一致。SQLite length 会在 NUL 处停止。
ALTER TABLE item ADD COLUMN offline_reason TEXT CHECK (
    offline_reason IS NULL OR (
        typeof(offline_reason) = 'text'
        AND instr(offline_reason, char(0)) = 0
        AND length(offline_reason) BETWEEN 1 AND 200
        AND trim(offline_reason, char(9,10,11,12,13,28,29,30,31,32,5760,
                                     8192,8193,8194,8195,8196,8197,8198,8200,8201,8202,
                                     8232,8233,8287,12288)) <> ''
    )
);

-- 阻止原外键的 ON DELETE SET NULL 删除已有物品的分类。
CREATE TRIGGER trg_category_in_use
BEFORE DELETE ON category
WHEN EXISTS (SELECT 1 FROM item WHERE category_id = OLD.category_id)
BEGIN
    SELECT RAISE(ABORT, '分类已被物品引用');
END;

CREATE TRIGGER trg_item_category_available_insert
BEFORE INSERT ON item
WHEN NEW.category_id IS NOT NULL
 AND NOT EXISTS (
    SELECT 1
      FROM category AS c
      LEFT JOIN category AS parent ON parent.category_id = c.parent_id
     WHERE c.category_id = NEW.category_id AND c.enabled = 1
       AND (c.parent_id IS NULL OR parent.enabled = 1)
 )
BEGIN
    SELECT RAISE(ABORT, '物品分类不可用');
END;

-- 物品保留原分类时允许编辑其他字段，即使分类已经停用。
CREATE TRIGGER trg_item_category_available_update
BEFORE UPDATE OF category_id ON item
WHEN NEW.category_id IS NOT NULL AND NEW.category_id IS NOT OLD.category_id
 AND NOT EXISTS (
    SELECT 1
      FROM category AS c
      LEFT JOIN category AS parent ON parent.category_id = c.parent_id
     WHERE c.category_id = NEW.category_id AND c.enabled = 1
       AND (c.parent_id IS NULL OR parent.enabled = 1)
 )
BEGIN
    SELECT RAISE(ABORT, '物品分类不可用');
END;
