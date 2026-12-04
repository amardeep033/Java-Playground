package com.eventrelay.servicea.common.security;

import com.eventrelay.servicea.apikey.ApiKeyService;
import com.eventrelay.servicea.apikey.ApiKeyPrincipal;
import com.eventrelay.servicea.auth.JwtUser;
import com.eventrelay.servicea.auth.access.ResourceAccess;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ApplicationAuthorization {
    private final ApiKeyService keys;
    private final ResourceAccess access;

    public ApplicationAuthorization(ApiKeyService keys, ResourceAccess access) {
        this.keys = keys;
        this.access = access;
    }

    // Middleware authenticates the user - Dashboard user(JWT) + API-key caller
    // but the service authorizes access to a specific application
    // An invalid explicitly supplied API key cannot silently fall back to JWT authentication.

    // @PreAuthorize calls this before the method starts.
    public boolean allowed(UUID app_id) {
        var key = ApiKeyPrincipal.current();
        if (key != null)
            return key.applicationId().equals(app_id);
        if (JwtUser.current() != null) {
            access.application(app_id);
            return true;
        }
        return false;
    }

    public void authorize(UUID app_id, String api_key) {

        // Dashboard JWT : Does user have access to appId?
        if (api_key == null && JwtUser.current() != null) {
            access.application(app_id);
            return;
        }

        // API key : re-check the authenticated key after locking
        var key = ApiKeyPrincipal.current();
        if (key == null)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid API key");
        if (!key.applicationId().equals(app_id)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "API key belongs to another application");
        }
        keys.requireActive(key);
    }
}

// authn of jwt and api key in middleware
// here authz of jwt and api key + check api key is still active
// @PreAuthorize checks once before entry -- then check again after locking explicitly
// we lock to prevent race condition at create ingestion + create replay
// both checks are needed for create ingestion + create replay
// api key -- create event, list events, list deliveries, get one event, get delivery, activity summary and replay
