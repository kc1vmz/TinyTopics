package com.kc1vmz.tinytopics.controller.ui;

import com.kc1vmz.tinytopics.accessor.ApplicationVersionAccessor;
import com.kc1vmz.tinytopics.accessor.ApplicationLicenseAccessor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class ApplicationUiController {
    private final int uiPort;
    private final int apiPort;
    private final ApplicationVersionAccessor version;
    private final ApplicationLicenseAccessor license;
    public ApplicationUiController(@Value("${tt.admin-http-port}") int uiPort,
            @Value("${server.port}") int apiPort,ApplicationVersionAccessor version,ApplicationLicenseAccessor license) {
        this.uiPort=uiPort;this.apiPort=apiPort;this.version=version;this.license=license;
    }
    @GetMapping("/configuration") public String configuration(Model model) {
        model.addAttribute("uiPort",uiPort);model.addAttribute("apiPort",apiPort);return "configuration";
    }
    @GetMapping("/help") public String help(Model model) {
        model.addAttribute("applicationVersion",version.get());
        model.addAttribute("licenseText",license.getText());
        return "help";
    }
}
