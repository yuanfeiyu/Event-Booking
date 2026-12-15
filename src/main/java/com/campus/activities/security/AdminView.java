package com.campus.activities.security;

import java.security.Principal;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
class AdminView {

    @ModelAttribute("adminName")
    String adminName(Principal principal) {
        return principal == null ? "" : principal.getName();
    }
}
