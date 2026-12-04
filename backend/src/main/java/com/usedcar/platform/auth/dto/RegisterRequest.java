package com.usedcar.platform.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 买家自助注册请求。
 * 注意：角色不由前端传入，服务端强制写死为 BUYER，防止越权注册。
 */
public record RegisterRequest(
        @NotBlank(message = "用户名不能为空")
        @Size(min = 4, max = 20, message = "用户名长度需在 4-20 位之间")
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 32, message = "密码长度需在 6-32 位之间")
        String password,

        @NotBlank(message = "姓名不能为空")
        @Size(max = 50, message = "姓名过长")
        String realName,

        @Size(max = 20, message = "手机号过长")
        String phone
) {
}
