package soa.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import soa.model.User;
import soa.repository.UserRepository;

/** Unit tests for UserService with a mocked repository (Mockito). */
class UserServiceTest {

    private UserRepository repository;
    private PasswordEncoder encoder;
    private UserService userService;

    @BeforeEach
    void setUp() {
        repository = mock(UserRepository.class);
        encoder = new BCryptPasswordEncoder();
        userService = new UserService(repository, encoder, true);
        when(repository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private User user(String username, String password, String role) {
        User u = new User();
        u.setUsername(username);
        u.setPassword(password);
        u.setRole(role);
        return u;
    }

    @Test
    @DisplayName("Positive: register hashes the password and gives USER role by default")
    void registerHashesPassword() {
        Object result = userService.register(user("ravi", "1234", null));

        assertThat(result).isInstanceOf(User.class);
        User saved = (User) result;
        assertThat(saved.getRole()).isEqualTo("USER");
        assertThat(saved.getPassword()).isNotEqualTo("1234").startsWith("$2");
        assertThat(encoder.matches("1234", saved.getPassword())).isTrue();
    }

    @Test
    @DisplayName("Negative: duplicate username is not saved")
    void duplicateUsername() {
        when(repository.findByUsername("ravi")).thenReturn(user("ravi", "x", "USER"));

        Object result = userService.register(user("ravi", "1234", null));

        assertThat(result).isEqualTo("Username already exists");
        verify(repository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("Negative: blank username/password or bad role is rejected")
    void invalidRegistration() {
        assertThatThrownBy(() -> userService.register(user("", "1234", null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> userService.register(user("ravi", null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> userService.register(user("ravi", "12", null)))
                .hasMessageContaining("at least 4");
        assertThatThrownBy(() -> userService.register(user("ravi", "1234", "SUPERUSER")))
                .hasMessage("role must be USER or ADMIN");
    }

    @Test
    @DisplayName("Negative: ADMIN registration can be switched off")
    void adminRegistrationDisabled() {
        UserService strict = new UserService(repository, encoder, false);
        assertThatThrownBy(() -> strict.register(user("boss", "1234", "ADMIN")))
                .hasMessage("ADMIN registration is disabled");
    }

    @Test
    @DisplayName("Positive: login with correct password returns the user")
    void loginSuccess() {
        when(repository.findByUsername("ravi")).thenReturn(user("ravi", encoder.encode("1234"), "ADMIN"));

        User user = userService.login("ravi", "1234");

        assertThat(user).isNotNull();
        assertThat(user.getRole()).isEqualTo("ADMIN");
    }

    @Test
    @DisplayName("Old users with plain text passwords can still login (role defaults to USER)")
    void legacyPlainPasswordLogin() {
        when(repository.findByUsername("old")).thenReturn(user("old", "pass", null));

        User user = userService.login("old", "pass");

        assertThat(user).isNotNull();
        assertThat(user.getRole()).isEqualTo("USER");
    }

    @Test
    @DisplayName("Negative: wrong password, unknown user or blank input returns null")
    void loginFailure() {
        when(repository.findByUsername("ravi")).thenReturn(user("ravi", encoder.encode("1234"), "USER"));

        assertThat(userService.login("ravi", "wrong")).isNull();
        assertThat(userService.login("nobody", "1234")).isNull();
        assertThat(userService.login("", "")).isNull();
    }
}
