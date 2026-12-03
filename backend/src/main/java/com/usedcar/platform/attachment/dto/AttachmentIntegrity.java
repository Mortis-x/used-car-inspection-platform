package com.usedcar.platform.attachment.dto;

/**
 * 附件指纹校验结果：重新取回对象存储中的文件计算 SHA-256，与入库指纹比对。
 */
public record AttachmentIntegrity(
        Long attachmentId,
        String fileName,
        String expectedHash,
        String actualHash,
        boolean matched,
        String message) {
}