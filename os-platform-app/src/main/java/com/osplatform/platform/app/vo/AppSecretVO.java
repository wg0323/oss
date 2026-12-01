package com.osplatform.platform.app.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 应用密钥，仅在创建与重置密钥时返回一次。
 *
 * @author os-platform
 */
@Data
@Schema(description = "应用密钥（仅本次返回，关闭后不可再查看）")
public class AppSecretVO {

    @Schema(description = "应用ID（字符串输出）", type = "string", example = "1750000000000000001")
    private Long id;

    @Schema(description = "AppKey", example = "ak_2f8c19d4e7b04a6c9d1e5f7a")
    private String appKey;

    @Schema(description = "AppSecret 明文，仅本次返回", example = "sk_5f3b9c2e7a1d4f6b8c0e2a4f6b8d0c2e")
    private String appSecret;
}
