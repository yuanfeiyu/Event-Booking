package com.campus.activities;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record RegistrationForm(
        @NotBlank(message = "请填写姓名")
        @Size(max = 80, message = "姓名最多填写 80 个字符")
        String name,
        @NotBlank(message = "请填写手机号")
        @Pattern(regexp = "1[3-9][0-9]{9}", message = "请输入有效的中国大陆手机号")
        String mobile,
        @NotNull(message = "请选择学院")
        Long collegeId) {

    RegistrationForm {
        name = name == null ? null : name.strip();
        mobile = mobile == null ? null : mobile.strip();
    }
}
