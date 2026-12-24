package com.spotr.web;

import java.time.Instant;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PingController {

    @GetMapping("/api/ping")
    Map<String, Object> ping() {
        return Map.of("app", "spotr", "status", "ok", "time", Instant.now().toString());
    }
}
