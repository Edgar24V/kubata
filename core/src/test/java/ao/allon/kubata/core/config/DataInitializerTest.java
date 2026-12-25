package ao.allon.kubata.core.config;

import ao.allon.kubata.core.domain.Role;
import ao.allon.kubata.core.domain.User;
import ao.allon.kubata.core.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataInitializerTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private Environment environment;

    @InjectMocks
    private DataInitializer dataInitializer;

    @Test
    void shouldCreateProvisionalSuperadminWithDevelopmentCredentials() throws Exception {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"dev"});
        when(environment.getProperty("KUBATA_BOOTSTRAP_ADMIN_EMAIL")).thenReturn(null);
        when(environment.getProperty("KUBATA_BOOTSTRAP_ADMIN_PASSWORD")).thenReturn(null);
        when(userRepository.count()).thenReturn(0L);
        when(userRepository.existsByEmail("admin@kubata.ao")).thenReturn(false);
        when(passwordEncoder.encode("Admin@123")).thenReturn("hashed-admin-password");

        dataInitializer.initData().run();

        verify(userRepository).save(argThat(user ->
                user.getCodigo() != null
                        && user.getCodigo().matches("USR-[A-F0-9]{8}")
                        && "Administrador Kubata".equals(user.getNome())
                        && "admin@kubata.ao".equals(user.getEmail())
                        && user.getRole() == Role.ADMIN
                        && user.isSuperadmin()
                        && user.isPasswordProvisoria()
                        && user.getPasswordChangedAt() == null
                        && "hashed-admin-password".equals(user.getPassword())
        ));
    }

    @Test
    void shouldRequireExplicitBootstrapPasswordOutsideDevelopment() {
        when(environment.getActiveProfiles()).thenReturn(new String[0]);
        when(environment.getProperty("KUBATA_BOOTSTRAP_ADMIN_EMAIL")).thenReturn(null);
        when(environment.getProperty("KUBATA_BOOTSTRAP_ADMIN_PASSWORD")).thenReturn(null);
        when(userRepository.count()).thenReturn(0L);

        assertThrows(IllegalStateException.class, () -> dataInitializer.initData().run());
    }
}
