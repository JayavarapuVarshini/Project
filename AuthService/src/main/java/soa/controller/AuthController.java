package soa.controller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import soa.model.User;
import soa.service.JwtService;
import soa.service.UserService;

@RestController
@RequestMapping("auth")
public class AuthController {

    JwtService JS;
    UserService US;

    public AuthController(JwtService JS, UserService US) {
        this.JS = JS;
        this.US = US;
    }

    // PUBLIC - POST /auth/register  {"username":"ravi","password":"1234","role":"USER"}
    @PostMapping("register")
    public Object register(@RequestBody User user) {
        Object result = US.register(user);
        if (result instanceof String message) {
            // "Username already exists"
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "code", 409,
                "message", message
            ));
        }
        return result;
    }

    // PUBLIC - POST /auth/login  {"username":"ravi","password":"1234"}
    @PostMapping("login")
    public Object login(@RequestBody Map<String, String> data) {

        String username = data.get("username");
        String password = data.get("password");

        User user = US.login(username, password);

        if (user != null) {

            String token = JS.generateToken(username, user.getRole());

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("code", 200);
            response.put("token", token);
            response.put("tokenType", "Bearer");
            response.put("role", user.getRole());
            response.put("expiresInSeconds", JS.getExpirationMs() / 1000);
            return response;
        }

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
            "code", 401,
            "message", "Invalid username or password"
        ));
    }

    // PROTECTED (any logged-in user) - GET /auth/profile  (Authorization: Bearer <token>)
    @GetMapping("profile")
    public Object profile(Authentication authentication) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("code", 200);
        response.put("username", authentication.getName());
        response.put("role", roleOf(authentication));
        User user = US.findByUsername(authentication.getName());
        if (user != null) {
            response.put("id", user.getId());
        }
        return response;
    }

    // PROTECTED - GET /auth/validate  -> tells if the token is valid (used for demo / other services)
    @GetMapping("validate")
    public Object validate(Authentication authentication) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("code", 200);
        response.put("valid", true);
        response.put("username", authentication.getName());
        response.put("role", roleOf(authentication));
        return response;
    }

    // ADMIN ONLY - GET /auth/admin/users
    @GetMapping("admin/users")
    public Object allUsers() {
        List<Map<String, Object>> users = new ArrayList<>();
        for (User u : US.getAllUsers()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("username", u.getUsername());
            m.put("role", u.getRole() == null ? "USER" : u.getRole());
            users.add(m);
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("code", 200);
        response.put("users", users);
        return response;
    }

    private String roleOf(Authentication authentication) {
        for (GrantedAuthority a : authentication.getAuthorities()) {
            String name = a.getAuthority();
            if (name != null && name.startsWith("ROLE_")) {
                return name.substring(5);
            }
        }
        return "USER";
    }
}
