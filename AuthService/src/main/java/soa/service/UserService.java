package soa.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import soa.model.User;
import soa.repository.UserRepository;

@Service
public class UserService {

    UserRepository UR;
    PasswordEncoder PE;
    boolean allowAdminRegistration;

    public UserService(UserRepository UR,
                       PasswordEncoder PE,
                       @Value("${auth.allow-admin-registration:true}") boolean allowAdminRegistration) {
        this.UR = UR;
        this.PE = PE;
        this.allowAdminRegistration = allowAdminRegistration;
    }

    public Object register(User user) {

        if (user == null || isBlank(user.getUsername()) || isBlank(user.getPassword())) {
            throw new IllegalArgumentException("username and password are required");
        }
        if (user.getPassword().length() < 4) {
            throw new IllegalArgumentException("password must be at least 4 characters");
        }

        String role = isBlank(user.getRole()) ? "USER" : user.getRole().trim().toUpperCase();
        if (!role.equals("USER") && !role.equals("ADMIN")) {
            throw new IllegalArgumentException("role must be USER or ADMIN");
        }
        if (role.equals("ADMIN") && !allowAdminRegistration) {
            throw new IllegalArgumentException("ADMIN registration is disabled");
        }

        if (UR.findByUsername(user.getUsername()) != null) {
            return "Username already exists";
        }

        user.setRole(role);
        // store the password as a BCrypt hash, never as plain text
        user.setPassword(PE.encode(user.getPassword()));

        return UR.save(user);
    }

    public User login(String username, String password) {

        if (isBlank(username) || isBlank(password)) {
            return null;
        }

        User user = UR.findByUsername(username);

        if (user != null && passwordMatches(password, user.getPassword())) {
            if (isBlank(user.getRole())) {
                user.setRole("USER"); // users created before roles were added
            }
            return user;
        }

        return null;
    }

    public User findByUsername(String username) {
        return UR.findByUsername(username);
    }

    public List<User> getAllUsers() {
        return UR.findAll();
    }

    /**
     * BCrypt hashes start with "$2". Older users that were saved before hashing
     * was added still have a plain text password, so both are supported.
     */
    private boolean passwordMatches(String raw, String stored) {
        if (stored == null) {
            return false;
        }
        if (stored.startsWith("$2")) {
            return PE.matches(raw, stored);
        }
        return stored.equals(raw);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
