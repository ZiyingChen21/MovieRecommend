package com.cc.movie.entity.request;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;

@Data
public class BaseUserRequest {
    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;
}
