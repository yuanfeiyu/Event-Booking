package com.campus.activities.settings;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class SettingsController {

    private final PublicAddressService addresses;
    private final PublicAddress current;
    private final String runtime;

    SettingsController(PublicAddressService addresses, PublicAddress current, Environment environment) {
        this.addresses = addresses;
        this.current = current;
        this.runtime = environment.matchesProfiles("docker-demo") ? "Docker 演示环境" : "本地运行";
    }

    @GetMapping("/admin/settings")
    String settings(Model model) {
        model.addAttribute("activeSection", "settings");
        model.addAttribute("runtime", runtime);
        model.addAttribute("address", current);
        if (!model.containsAttribute("input")) {
            model.addAttribute("input", current.fixed());
        }
        return "admin/settings";
    }

    @PostMapping("/admin/settings")
    String specify(@RequestParam String address, Model model, RedirectAttributes redirect) {
        try {
            addresses.specify(address, current.browser());
        } catch (IllegalArgumentException ex) {
            model.addAttribute("input", address);
            model.addAttribute("error", "请填写有效的 IPv4 或完整的 HTTP、HTTPS 地址，只保留协议、主机和端口。");
            return settings(model);
        }
        redirect.addFlashAttribute("notice", "公开访问地址已保存。请重新打开海报和签到二维码，再分享给参与人。");
        return "redirect:/admin/settings";
    }

    @PostMapping("/admin/settings/follow")
    String follow(RedirectAttributes redirect) {
        addresses.follow();
        redirect.addFlashAttribute("notice", "已恢复跟随访问地址。请重新打开海报和签到二维码。");
        return "redirect:/admin/settings";
    }
}
