package com.training.demo;

import java.time.Instant;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HelloController {
    @GetMapping("/")
    public Map<String, Object> home() {
        return Map.of(
            "application", "Spring Boot DevOps Demo",
            "message", "Application is running!",
            "pipeline", "GitHub -> Jenkins -> Docker -> Kubernetes",
            "timestamp", Instant.now().toString()
        );
    }

    @GetMapping("/api/hello")
    public Map<String, String> hello() {
        return Map.of("message", "Hello students! Your CI/CD deployment is successful.");
    }
}
