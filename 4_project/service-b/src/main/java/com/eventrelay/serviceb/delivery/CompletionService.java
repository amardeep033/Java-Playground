package com.eventrelay.serviceb.delivery;

import com.eventrelay.serviceb.auth.InternalServiceToken;
import com.eventrelay.serviceb.delivery.dto.DeliveryCompletionPage;
import com.eventrelay.serviceb.delivery.persistence.DeliveryStore;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class CompletionService {
    private final DeliveryStore store;
    private final InternalServiceToken token;

    public CompletionService(DeliveryStore store, InternalServiceToken token) {
        this.store = store;
        this.token = token;
    }

    // ------------------------------------------------

    public DeliveryCompletionPage list(String authorization, Instant after, UUID after_id, int size) {

        // check internal service token
        if (!token.matches(authorization))
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Service authentication required");

        if (size < 1 || size > 20 || after.isBefore(Instant.EPOCH))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid completion cursor");

        return new DeliveryCompletionPage(store.completions(after, after_id, size));
    }
}
