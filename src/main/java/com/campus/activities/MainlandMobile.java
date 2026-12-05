package com.campus.activities;

final class MainlandMobile {

    static final String FORMAT = "1[3-9][0-9]{9}";

    private MainlandMobile() {}

    static String normalize(String mobile) {
        return mobile == null ? null : mobile.strip();
    }
}
