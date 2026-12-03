ALTER TABLE attachment
    ADD COLUMN object_hash CHAR(64) NULL COMMENT '对象存储中文件内容的 SHA-256，用于事后完整性校验' AFTER origin_hash;