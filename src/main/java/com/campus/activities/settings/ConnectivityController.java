package com.campus.activities.settings;

import java.io.IOException;

import com.campus.activities.ActivityQrCodes;
import com.google.zxing.WriterException;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
class ConnectivityController {
    private final ConnectivityCheck check;
    private final ActivityQrCodes codes;

    ConnectivityController(ConnectivityCheck check, ActivityQrCodes codes) {
        this.check = check;
        this.codes = codes;
    }

    @GetMapping("/admin/settings/connectivity/{token}/qr.png")
    ResponseEntity<byte[]> qr(@PathVariable String token) throws IOException, WriterException {
        String url = check.url(token);
        return url == null ? ResponseEntity.notFound().build() : codes.image(url);
    }

    @GetMapping("/admin/settings/connectivity/{token}")
    @ResponseBody
    Result status(@PathVariable String token) {
        return new Result(check.state(token));
    }

    record Result(ConnectivityCheck.State state) {}

    @GetMapping("/connectivity/{token}")
    String visit(@PathVariable String token, HttpServletResponse response, Model model) {
        boolean connected = check.visit(token);
        if (!connected) {
            response.setStatus(HttpServletResponse.SC_GONE);
        }
        model.addAttribute("connected", connected);
        return "public/connectivity";
    }
}
