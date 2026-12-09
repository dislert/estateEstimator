package com.example.estateestimator.common;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Удобный вход в статическую Swagger UI без авторизации. */
@Controller
public class DocsController {

    @GetMapping({"/docs", "/docs/"})
    public String docs() {
        return "redirect:/docs/index.html";
    }
}
