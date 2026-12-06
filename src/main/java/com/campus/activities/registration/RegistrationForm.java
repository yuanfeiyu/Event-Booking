package com.campus.activities.registration;

import com.campus.activities.MainlandMobile;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record RegistrationForm(
        @NotBlank(message = "请填写姓名")
        @Size(max = 80, message = "姓名最多填写 80 个字符")
        String name,
        @NotBlank(message = "请填写手机号")
        @Pattern(regexp = MainlandMobile.FORMAT, message = "请输入有效的中国大陆手机号")
        String mobile,
        @NotNull(message = "请选择学院")
        Long collegeId) {

    RegistrationForm {
        name = name == null ? null : name.strip();
        mobile = MainlandMobile.normalize(mobile);
    }

    RegistrationSubmission submission() {
        return new RegistrationSubmission(name, mobile, collegeId);
    }
}
