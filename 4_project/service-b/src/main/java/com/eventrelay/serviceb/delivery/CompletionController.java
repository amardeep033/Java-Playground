package com.eventrelay.serviceb.delivery;

import com.eventrelay.serviceb.common.ApiPaths;
import com.eventrelay.serviceb.delivery.dto.DeliveryCompletionPage;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(ApiPaths.INTERNAL_V1_DELIVERY_COMPLETIONS) //v1 in path -- identify the API contract
public class CompletionController {
    // request dto: none (query/path parameters only)
    // response dto: DeliveryCompletionPage

    private final CompletionService service;

    public CompletionController(CompletionService service) {
        this.service = service;
    }

    // ------------------------------------------------

    // get request therefore no @RequestBody
    @GetMapping
    public ResponseEntity<DeliveryCompletionPage> list(
            // alternative is to fetch via @RequestHeader(HttpHeaders.AUTHORIZATION) -- to fetch internal service token
            HttpServletRequest request,
            @RequestParam(defaultValue = "1970-01-01T00:00:00Z") Instant after,
            @RequestParam(defaultValue = "00000000-0000-0000-0000-000000000000") UUID afterId,
            @RequestParam(defaultValue = "20") int size) {

        return ResponseEntity.ok()
                // in header: Cache-Control: no-store -- This tells clients and intermediate caches not to store the response
                .cacheControl(CacheControl.noStore())
                .body(service.list(request.getHeader(HttpHeaders.AUTHORIZATION), after, afterId, size));

    }
}
