-- 集成测试专用表结构（与 docs/db/001_schema.sql 对应表保持一致，仅用于 Testcontainers MySQL）
CREATE TABLE `os_app` (
  `id` bigint unsigned NOT NULL COMMENT '主键（雪花ID）',
  `app_name` varchar(64) NOT NULL COMMENT '应用名称',
  `app_key` char(32) NOT NULL COMMENT '应用标识（对外）',
  `app_secret_enc` varchar(255) NOT NULL COMMENT '应用密钥（AES-GCM 密文）',
  `status` tinyint unsigned NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
  `quota_bytes` bigint unsigned NOT NULL DEFAULT 10737418240 COMMENT '容量配额（字节）',
  `quota_files` bigint unsigned NOT NULL DEFAULT 100000 COMMENT '文件数配额',
  `max_file_size` bigint unsigned NOT NULL DEFAULT 107374182400 COMMENT '单文件上限（字节，默认100GiB）',
  `allowed_types` json NOT NULL COMMENT 'MIME 白名单（JSON 数组，支持 image/* 通配）',
  `multipart_threshold` int unsigned NOT NULL DEFAULT 8388608 COMMENT '普通上传阈值（字节，默认8MiB）',
  `is_instant_upload_enabled` tinyint unsigned NOT NULL DEFAULT 0 COMMENT '秒传开关：0-关闭，1-开启',
  `remark` varchar(255) DEFAULT NULL COMMENT '备注',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_app_key` (`app_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='应用（租户）';

CREATE TABLE `os_object` (
  `id` bigint unsigned NOT NULL COMMENT '主键（雪花ID）',
  `object_key` varchar(128) NOT NULL COMMENT '对象键（平台生成）',
  `bucket` varchar(63) NOT NULL COMMENT '桶名',
  `sha256` char(64) DEFAULT NULL COMMENT '内容SHA-256（客户端声明，秒传索引）',
  `size` bigint unsigned NOT NULL COMMENT '对象大小（字节）',
  `etag` varchar(100) DEFAULT NULL COMMENT 'MinIO ETag（去引号；分片对象为复合格式）',
  `content_type` varchar(128) DEFAULT NULL COMMENT '内容类型',
  `ref_count` int unsigned NOT NULL DEFAULT 0 COMMENT '引用计数（AVAILABLE 文件记录数）',
  `status` tinyint unsigned NOT NULL DEFAULT 1 COMMENT '状态：1-ACTIVE，2-RECLAIMED',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_object_key` (`object_key`),
  KEY `idx_status_ref` (`status`,`ref_count`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='物理对象';

CREATE TABLE `os_file` (
  `id` bigint unsigned NOT NULL COMMENT '主键（雪花ID）',
  `file_id` char(36) NOT NULL COMMENT '文件ID（UUIDv7，对外唯一标识）',
  `app_id` bigint unsigned NOT NULL COMMENT '所属应用ID',
  `biz_key` varchar(128) DEFAULT NULL COMMENT '业务文件键（应用内活跃态唯一）',
  `object_key` varchar(128) NOT NULL COMMENT '对象键',
  `file_name` varchar(255) NOT NULL COMMENT '原始文件名（仅展示，不参与对象键）',
  `content_type` varchar(128) NOT NULL COMMENT '内容类型',
  `size` bigint unsigned NOT NULL COMMENT '大小（字节）',
  `sha256` char(64) DEFAULT NULL COMMENT '客户端声明的SHA-256',
  `status` tinyint unsigned NOT NULL COMMENT '状态：1-PENDING，2-UPLOADING，3-COMPLETING，4-AVAILABLE，5-DELETED，6-EXPIRED，7-ABORTED，8-FAILED',
  `biz_key_active` varchar(128) GENERATED ALWAYS AS (CASE WHEN `status` IN (5,6,7,8) THEN NULL ELSE `biz_key` END) STORED COMMENT '活跃态业务键（唯一索引用）',
  `delete_time` datetime(3) DEFAULT NULL COMMENT '软删时间（DELETED 时写入）',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_file_id` (`file_id`),
  UNIQUE KEY `uk_app_biz` (`app_id`,`biz_key_active`),
  KEY `idx_app_sha` (`app_id`,`sha256`,`size`),
  KEY `idx_app_status` (`app_id`,`status`),
  KEY `idx_object_key` (`object_key`(64))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='文件记录';

CREATE TABLE `os_audit_log` (
  `id` bigint unsigned NOT NULL COMMENT '主键（雪花ID）',
  `app_id` bigint unsigned DEFAULT NULL COMMENT '应用ID（管理端登录等动作可为空）',
  `file_id` char(36) DEFAULT NULL COMMENT '文件ID',
  `action` varchar(32) NOT NULL COMMENT '动作',
  `source_ip` varchar(45) NOT NULL COMMENT '来源IP',
  `result` tinyint unsigned NOT NULL COMMENT '结果：1-成功，0-失败',
  `error_code` int unsigned DEFAULT NULL COMMENT '失败时的业务错误码',
  `cost_ms` int unsigned NOT NULL DEFAULT 0 COMMENT '耗时（毫秒）',
  `operator` varchar(64) DEFAULT NULL COMMENT '业务透传操作人',
  `biz_trace_id` varchar(64) DEFAULT NULL COMMENT '业务透传跟踪ID',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_app_time` (`app_id`,`create_time`),
  KEY `idx_file_time` (`file_id`,`create_time`),
  KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='操作审计';

CREATE TABLE `os_quota_usage` (
  `id` bigint unsigned NOT NULL COMMENT '主键（雪花ID）',
  `app_id` bigint unsigned NOT NULL COMMENT '应用ID',
  `used_bytes` bigint unsigned NOT NULL DEFAULT 0 COMMENT '正式占用容量（字节）',
  `used_files` bigint unsigned NOT NULL DEFAULT 0 COMMENT '正式占用文件数',
  `reserved_bytes` bigint unsigned NOT NULL DEFAULT 0 COMMENT '预占容量（字节）',
  `reserved_files` bigint unsigned NOT NULL DEFAULT 0 COMMENT '预占文件数',
  `calibrated_at` datetime(3) DEFAULT NULL COMMENT '最近校准时间',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_app_id` (`app_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='配额用量';
