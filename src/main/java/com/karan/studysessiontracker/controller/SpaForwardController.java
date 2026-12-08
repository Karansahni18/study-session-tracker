package com.karan.studysessiontracker.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * When the built web app is packaged inside this application (see the Dockerfile), its pages are
 * addresses like /tasks or /code/two-sum that exist only in the browser's router. This sends those
 * to index.html so that opening or reloading such an address works. API, docs and file requests
 * (anything containing a dot) are not affected.
 */
@Controller
public class SpaForwardController {

    private static final String PAGE = "(?!api|actuator|swagger-ui|v3|assets|error)[^.]+";

    @GetMapping({"/{first:" + PAGE + "}", "/{first:" + PAGE + "}/{second:[^.]+}"})
    public String forwardToWebApp() {
        return "forward:/index.html";
    }
}
