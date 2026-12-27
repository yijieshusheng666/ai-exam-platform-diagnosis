package com.aiexam.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 单页应用路由兜底：非 /api 的前端路由刷新时回退到 index.html。
 * 静态资源由 Spring Boot 默认的 classpath:/static/ 提供。
 */
@Controller
public class SpaForwardController {

    @GetMapping({
            "/login",
            "/home",
            "/student/exams/{id}/take",
            "/teacher/grading/{id}",
            "/student/{path:[^\\.]*}",
            "/teacher/{path:[^\\.]*}",
            "/admin/{path:[^\\.]*}"
    })
    public String forward() {
        return "forward:/index.html";
    }
}
