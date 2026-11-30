-- item 模块：进货推荐与共享进货清单（41表升级为45表，幂等）
-- 仅允许现行 new_system/new_system_test；全新空库只执行 new_system_baseline.sql。

DELIMITER //
DROP PROCEDURE IF EXISTS migrate_item_purchase_list //
CREATE PROCEDURE migrate_item_purchase_list()
BEGIN
  IF DATABASE() NOT IN ('new_system', 'new_system_test') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '进货清单迁移仅允许new_system/new_system_test';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.tables
      WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE') NOT BETWEEN 41 AND 45 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '进货清单迁移前置校验失败：目标库必须为41至45表';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.tables
      WHERE table_schema = DATABASE() AND table_name = 'material_document_line') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '进货清单迁移前置校验失败：物料单据结构不存在';
  END IF;
  IF EXISTS (SELECT 1 FROM sys_permission WHERE id IN (4031, 4032, 4033)
      AND permission_code NOT IN ('item:purchase:list', 'item:purchase:analyze', 'item:purchase:manage')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '进货清单权限ID与现有定义冲突';
  END IF;
  IF EXISTS (SELECT 1 FROM sys_menu WHERE id = 4114 AND menu_code <> 'item_purchase') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '进货清单菜单ID与现有定义冲突';
  END IF;

  CREATE TABLE IF NOT EXISTS purchase_analysis_run (
    id BIGINT NOT NULL COMMENT '主键（雪花ID）',
    trigger_type VARCHAR(32) NOT NULL COMMENT 'SCHEDULED/MANUAL',
    status VARCHAR(32) NOT NULL COMMENT 'RUNNING/SUCCEEDED/FAILED',
    analysis_start_at DATETIME(3) NOT NULL COMMENT '分析窗口开始（UTC，包含）',
    analysis_end_at DATETIME(3) NOT NULL COMMENT '分析窗口结束（UTC，不包含）',
    analysis_days INT NOT NULL COMMENT '分析窗口天数快照',
    target_coverage_days INT NOT NULL COMMENT '目标覆盖天数快照',
    evaluated_count INT NOT NULL DEFAULT 0 COMMENT '评估耗材种数',
    recommended_count INT NOT NULL DEFAULT 0 COMMENT '正数推荐条数',
    error_message VARCHAR(1024) DEFAULT NULL COMMENT '批次失败原因',
    started_at DATETIME(3) NOT NULL COMMENT '开始时间（UTC）',
    finished_at DATETIME(3) DEFAULT NULL COMMENT '完成时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT (UTC_TIMESTAMP(3)),
    update_time DATETIME(3) NOT NULL DEFAULT (UTC_TIMESTAMP(3)) ON UPDATE CURRENT_TIMESTAMP(3),
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '批次历史固定0',
    create_user_id BIGINT DEFAULT NULL,
    update_user_id BIGINT DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_purchase_run_status_finish (status, finished_at),
    KEY idx_purchase_run_create (create_time),
    CONSTRAINT chk_purchase_run_trigger CHECK (trigger_type IN ('SCHEDULED', 'MANUAL')),
    CONSTRAINT chk_purchase_run_status CHECK (status IN ('RUNNING', 'SUCCEEDED', 'FAILED')),
    CONSTRAINT chk_purchase_run_days CHECK (analysis_days > 0 AND target_coverage_days > 0),
    CONSTRAINT chk_purchase_run_window CHECK (analysis_start_at < analysis_end_at),
    CONSTRAINT chk_purchase_run_counts CHECK (evaluated_count >= 0 AND recommended_count >= 0),
    CONSTRAINT chk_purchase_run_finish CHECK ((status = 'SUCCEEDED' AND finished_at IS NOT NULL) OR status IN ('RUNNING', 'FAILED')),
    CONSTRAINT chk_purchase_run_deleted CHECK (deleted = 0)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='进货推荐分析批次表';

  CREATE TABLE IF NOT EXISTS purchase_list (
    id BIGINT NOT NULL COMMENT '主键（雪花ID）',
    list_no VARCHAR(64) NOT NULL COMMENT '清单业务编号',
    status VARCHAR(32) NOT NULL COMMENT 'OPEN/CLOSED',
    remark VARCHAR(512) DEFAULT NULL,
    version INT NOT NULL DEFAULT 0,
    closed_by BIGINT DEFAULT NULL,
    closed_at DATETIME(3) DEFAULT NULL,
    open_key TINYINT GENERATED ALWAYS AS (IF(status = 'OPEN', 1, NULL)) STORED COMMENT 'OPEN清单唯一键',
    create_time DATETIME(3) NOT NULL DEFAULT (UTC_TIMESTAMP(3)),
    update_time DATETIME(3) NOT NULL DEFAULT (UTC_TIMESTAMP(3)) ON UPDATE CURRENT_TIMESTAMP(3),
    deleted TINYINT NOT NULL DEFAULT 0,
    create_user_id BIGINT DEFAULT NULL,
    update_user_id BIGINT DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_purchase_list_no (list_no),
    UNIQUE KEY uk_purchase_list_open_key (open_key),
    KEY idx_purchase_list_status_create (status, create_time),
    CONSTRAINT fk_purchase_list_closed_by FOREIGN KEY (closed_by) REFERENCES sys_user (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_purchase_list_status CHECK (status IN ('OPEN', 'CLOSED')),
    CONSTRAINT chk_purchase_list_closed CHECK ((status = 'CLOSED' AND closed_by IS NOT NULL AND closed_at IS NOT NULL) OR (status = 'OPEN' AND closed_by IS NULL AND closed_at IS NULL)),
    CONSTRAINT chk_purchase_list_version CHECK (version >= 0),
    CONSTRAINT chk_purchase_list_deleted CHECK (deleted IN (0, 1))
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='共享进货清单主表';

  CREATE TABLE IF NOT EXISTS purchase_list_line (
    id BIGINT NOT NULL COMMENT '主键（雪花ID）',
    purchase_list_id BIGINT NOT NULL COMMENT '所属清单',
    material_id BIGINT NOT NULL COMMENT '计划进货物料',
    material_type_snapshot VARCHAR(32) NOT NULL COMMENT '物料类型快照',
    material_name_snapshot VARCHAR(128) NOT NULL COMMENT '物料名称快照',
    specification_snapshot VARCHAR(256) DEFAULT NULL COMMENT '规格快照',
    base_unit_snapshot VARCHAR(32) NOT NULL COMMENT '单位快照',
    quantity DECIMAL(18,3) NOT NULL COMMENT '计划进货数量（整数）',
    source_type VARCHAR(32) NOT NULL COMMENT 'MANUAL/RECOMMENDATION/MIXED',
    remark VARCHAR(512) DEFAULT NULL,
    version INT NOT NULL DEFAULT 0,
    create_time DATETIME(3) NOT NULL DEFAULT (UTC_TIMESTAMP(3)),
    update_time DATETIME(3) NOT NULL DEFAULT (UTC_TIMESTAMP(3)) ON UPDATE CURRENT_TIMESTAMP(3),
    deleted TINYINT NOT NULL DEFAULT 0,
    create_user_id BIGINT DEFAULT NULL,
    update_user_id BIGINT DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_purchase_list_material (purchase_list_id, material_id),
    KEY idx_purchase_line_material (material_id, deleted),
    KEY idx_purchase_line_list (purchase_list_id, deleted),
    CONSTRAINT fk_purchase_line_list FOREIGN KEY (purchase_list_id) REFERENCES purchase_list (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_purchase_line_material FOREIGN KEY (material_id) REFERENCES material (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_purchase_line_type CHECK (material_type_snapshot IN ('CONSUMABLE', 'FIXED_ASSET')),
    CONSTRAINT chk_purchase_line_quantity CHECK (quantity > 0),
    CONSTRAINT chk_purchase_line_source CHECK (source_type IN ('MANUAL', 'RECOMMENDATION', 'MIXED')),
    CONSTRAINT chk_purchase_line_version CHECK (version >= 0),
    CONSTRAINT chk_purchase_line_deleted CHECK (deleted IN (0, 1))
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='进货清单物料行表';

  CREATE TABLE IF NOT EXISTS purchase_recommendation (
    id BIGINT NOT NULL COMMENT '主键（雪花ID）',
    run_id BIGINT NOT NULL COMMENT '分析批次',
    material_id BIGINT NOT NULL COMMENT '被推荐耗材',
    material_name_snapshot VARCHAR(128) NOT NULL,
    specification_snapshot VARCHAR(256) DEFAULT NULL,
    base_unit_snapshot VARCHAR(32) NOT NULL,
    issued_quantity DECIMAL(18,3) NOT NULL,
    returned_quantity DECIMAL(18,3) NOT NULL,
    consumed_quantity DECIMAL(18,3) NOT NULL,
    lost_quantity DECIMAL(18,3) NOT NULL,
    damaged_quantity DECIMAL(18,3) NOT NULL,
    outstanding_issue_quantity DECIMAL(18,3) NOT NULL,
    estimated_usage_quantity DECIMAL(18,3) NOT NULL,
    usage_days INT NOT NULL,
    daily_usage_quantity DECIMAL(18,6) NOT NULL,
    target_stock_quantity DECIMAL(18,3) NOT NULL,
    available_quantity DECIMAL(18,3) NOT NULL,
    reserved_quantity DECIMAL(18,3) NOT NULL,
    cart_quantity DECIMAL(18,3) NOT NULL,
    recommended_quantity DECIMAL(18,3) NOT NULL,
    reason_text VARCHAR(1024) NOT NULL,
    status VARCHAR(32) NOT NULL COMMENT 'PENDING/ACCEPTED/REJECTED/SUPERSEDED',
    accepted_quantity DECIMAL(18,3) DEFAULT NULL,
    accepted_line_id BIGINT DEFAULT NULL,
    decision_by BIGINT DEFAULT NULL,
    decision_at DATETIME(3) DEFAULT NULL,
    decision_reason VARCHAR(512) DEFAULT NULL,
    create_time DATETIME(3) NOT NULL DEFAULT (UTC_TIMESTAMP(3)),
    update_time DATETIME(3) NOT NULL DEFAULT (UTC_TIMESTAMP(3)) ON UPDATE CURRENT_TIMESTAMP(3),
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '推荐历史固定0',
    create_user_id BIGINT DEFAULT NULL,
    update_user_id BIGINT DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_purchase_recommendation_run_material (run_id, material_id),
    KEY idx_purchase_recommendation_status_material (status, material_id),
    KEY idx_purchase_recommendation_material_time (material_id, create_time),
    KEY idx_purchase_recommendation_line (accepted_line_id),
    CONSTRAINT fk_purchase_recommendation_run FOREIGN KEY (run_id) REFERENCES purchase_analysis_run (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_purchase_recommendation_material FOREIGN KEY (material_id) REFERENCES material (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_purchase_recommendation_line FOREIGN KEY (accepted_line_id) REFERENCES purchase_list_line (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_purchase_recommendation_decider FOREIGN KEY (decision_by) REFERENCES sys_user (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_purchase_recommendation_quantities CHECK (issued_quantity >= 0 AND returned_quantity >= 0 AND consumed_quantity >= 0 AND lost_quantity >= 0 AND damaged_quantity >= 0 AND outstanding_issue_quantity >= 0 AND estimated_usage_quantity >= 0 AND daily_usage_quantity >= 0 AND target_stock_quantity >= 0 AND available_quantity >= 0 AND reserved_quantity >= 0 AND cart_quantity >= 0 AND recommended_quantity > 0),
    CONSTRAINT chk_purchase_recommendation_days CHECK (usage_days > 0),
    CONSTRAINT chk_purchase_recommendation_status CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'SUPERSEDED')),
    CONSTRAINT chk_purchase_recommendation_accepted CHECK (status <> 'ACCEPTED' OR (accepted_quantity > 0 AND accepted_line_id IS NOT NULL AND decision_by IS NOT NULL AND decision_at IS NOT NULL)),
    CONSTRAINT chk_purchase_recommendation_rejected CHECK (status <> 'REJECTED' OR (decision_by IS NOT NULL AND decision_at IS NOT NULL)),
    CONSTRAINT chk_purchase_recommendation_deleted CHECK (deleted = 0)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='耗材进货推荐表';

  INSERT IGNORE INTO sys_permission (id, permission_code, permission_name, module_code, enabled) VALUES
  (4031, 'item:purchase:list', '进货清单查询', 'item', 1),
  (4032, 'item:purchase:analyze', '进货推荐分析', 'item', 1),
  (4033, 'item:purchase:manage', '进货清单维护', 'item', 1);

  INSERT IGNORE INTO sys_menu
  (id, parent_id, menu_code, menu_name, route_path, component_key, permission_id, menu_type, sort_order, enabled) VALUES
  (4114, 4101, 'item_purchase', '进货清单', NULL, NULL, 4031, 'ACTION', 14, 1);

  INSERT IGNORE INTO sys_role_permission (id, role_id, permission_id, enabled) VALUES
  (4246, 1, 4031, 1), (4247, 1, 4032, 1), (4248, 1, 4033, 1);
  INSERT IGNORE INTO sys_role_menu (id, role_id, menu_id, enabled) VALUES
  (4313, 1, 4114, 1);

  IF (SELECT COUNT(*) FROM information_schema.tables
      WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE') <> 45 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '进货清单迁移完成校验失败：必须为45表';
  END IF;
  IF (SELECT COUNT(*) FROM sys_permission WHERE id BETWEEN 4001 AND 4033 AND module_code = 'item') <> 33 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '进货清单权限种子不完整';
  END IF;
  IF (SELECT COUNT(*) FROM sys_role_permission rp JOIN sys_permission p ON p.id = rp.permission_id
      WHERE rp.role_id = 1 AND p.module_code = 'item' AND rp.enabled = 1 AND rp.deleted = 0) <> 25 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '进货清单管理员权限绑定不完整';
  END IF;
  IF EXISTS (SELECT 1 FROM sys_role_permission rp JOIN sys_permission p ON p.id = rp.permission_id
      WHERE rp.role_id IN (2, 3, 5) AND p.id IN (4031, 4032, 4033)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '进货清单权限不得授予教师、学生或运维管理员';
  END IF;
END //
CALL migrate_item_purchase_list() //
DROP PROCEDURE migrate_item_purchase_list //
DELIMITER ;
