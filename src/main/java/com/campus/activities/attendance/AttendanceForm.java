package com.campus.activities.attendance;

import com.campus.activities.MainlandMobile;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

record AttendanceForm(
        @NotBlank(message = "请填写报名时使用的手机号")
        @Pattern(regexp = MainlandMobile.FORMAT, message = "请输入有效的中国大陆手机号")
        String mobile) {

    AttendanceForm {
        mobile = MainlandMobile.normalize(mobile);
    }
}
