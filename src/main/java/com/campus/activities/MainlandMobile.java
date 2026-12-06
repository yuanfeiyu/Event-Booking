package com.campus.activities;

public final class MainlandMobile {

    public static final String FORMAT = "1[3-9][0-9]{9}";

    private MainlandMobile() {}

    public static String normalize(String mobile) {
        return mobile == null ? null : mobile.strip();
    }
}
