-- 需求信息表
CREATE TABLE IF NOT EXISTS t_requirement (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    requirement_name VARCHAR(200) NOT NULL COMMENT '需求名称',
    requirement_desc TEXT COMMENT '需求描述',
    product_manager VARCHAR(100) NOT NULL COMMENT '产品经理',
    belong_system VARCHAR(100) NOT NULL COMMENT '归属系统',
    initial_workload DECIMAL(10,2) NOT NULL COMMENT '初核工作量（人天）',
    initial_amount DECIMAL(12,2) NOT NULL COMMENT '初核金额（元）',
    final_workload DECIMAL(10,2) COMMENT '最终核定工作量（人天）',
    reduced_workload DECIMAL(10,2) COMMENT '核减工作量（人天）',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0待填写 1已填写 2已核定',
    import_batch_no VARCHAR(64) COMMENT '导入批次号',
    create_by VARCHAR(100) COMMENT '导入人',
    remark VARCHAR(500) COMMENT '备注',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_requirement_name_pm_system (requirement_name, product_manager, belong_system),
    KEY idx_status (status),
    KEY idx_product_manager (product_manager),
    KEY idx_belong_system (belong_system),
    KEY idx_import_batch_no (import_batch_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='需求信息表';
