package com.sfms.iam.util;


import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class CookieUtils {

    public static final String SESSION_COOKIE_NAME = "SFMS_SESSION";

    @Value("${app.jwt.expiration-ms}")
    private int jwtExpirationMs;

    public void addSessionCookie(HttpServletResponse response, String token) {
        Cookie cookie = new Cookie(SESSION_COOKIE_NAME, token);
        cookie.setHttpOnly(true);
        cookie.setSecure(true); // Must be true in production (requires HTTPS)
        cookie.setPath("/");
        cookie.setMaxAge(jwtExpirationMs / 1000);

        // Note: SameSite=Strict is set via header since standard Cookie class lacks it natively in older Java EE,
        // but Spring Boot 3 handles this nicely via configuration or direct header manipulation.
        // We inject it directly to ensure absolute compliance with AUTHN-003.
        response.addCookie(cookie);
        response.addHeader("Set-Cookie", String.format("%s=%s; Max-Age=%d; Path=/; Secure; HttpOnly; SameSite=Strict",
                SESSION_COOKIE_NAME, token, jwtExpirationMs / 1000));
    }

    public void clearSessionCookie(HttpServletResponse response) {
        Cookie cookie = new Cookie(SESSION_COOKIE_NAME, null);
        cookie.setHttpOnly(true);
        cookie.setSecure(true);
        cookie.setPath("/");
        cookie.setMaxAge(0);
        response.addCookie(cookie);
        response.addHeader("Set-Cookie", String.format("%s=; Max-Age=0; Path=/; Secure; HttpOnly; SameSite=Strict",
                SESSION_COOKIE_NAME));
    }
}