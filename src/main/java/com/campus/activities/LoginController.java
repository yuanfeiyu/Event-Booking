package com.campus.activities;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class LoginController {

    @GetMapping("/")
    String home() {
        return "redirect:/admin/activities";
    }

    @GetMapping("/login")
    String login() {
        return "login";
    }
}
