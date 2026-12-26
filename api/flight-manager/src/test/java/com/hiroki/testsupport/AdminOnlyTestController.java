package com.hiroki.testsupport;

import com.hiroki.flight_manager.security.AccessRules;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/test")
public class AdminOnlyTestController {

    @GetMapping("/admin-only")
    @PreAuthorize(AccessRules.ADMIN)
    public Map<String, String> adminOnly() {
        return Map.of("ok", "true");
    }
}
