package soa.security;

import java.io.IOException;
import java.time.LocalDateTime;

import jakarta.servlet.http.HttpServletResponse;

/** Writes a small JSON error for security failures (401 / 403). */
public final class SecurityResponses {

    private SecurityResponses() {
    }

    public static void write(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        String error = status == 401 ? "Unauthorized" : status == 403 ? "Forbidden" : "Error";
        response.getWriter().write("{\"code\":" + status
                + ",\"error\":\"" + error + "\""
                + ",\"message\":\"" + message.replace("\"", "'") + "\""
                + ",\"timestamp\":\"" + LocalDateTime.now() + "\"}");
    }
}
