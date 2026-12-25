package ao.allon.kubata.core.config;

import ao.allon.kubata.core.domain.Role;
import ao.allon.kubata.core.domain.User;
import ao.allon.kubata.core.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class DataInitializer {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);
    private static final String DEFAULT_ADMIN_EMAIL = "admin@kubata.ao";
    private static final String DEVELOPMENT_ADMIN_PASSWORD = "Admin@123";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;

    public DataInitializer(UserRepository userRepository,
                           PasswordEncoder passwordEncoder,
                           Environment environment) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.environment = environment;
    }

    @Bean
    public CommandLineRunner initData() {
        return args -> {
            if (userRepository.count() != 0) {
                return;
            }

            boolean development = java.util.Arrays.asList(environment.getActiveProfiles()).contains("dev");
            // O Spring Environment agrega application-*.properties, variáveis de
            // ambiente e propriedades -D, sem acoplar o inicializador ao processo OS.
            String adminEmail = firstNonBlank(
                    environment.getProperty("KUBATA_BOOTSTRAP_ADMIN_EMAIL"),
                    DEFAULT_ADMIN_EMAIL
            );
            String adminPassword = firstNonBlank(
                    environment.getProperty("KUBATA_BOOTSTRAP_ADMIN_PASSWORD"),
                    development ? DEVELOPMENT_ADMIN_PASSWORD : null
            );

            if (adminPassword == null) {
                throw new IllegalStateException(
                        "Primeira instalação do Kubata: defina KUBATA_BOOTSTRAP_ADMIN_PASSWORD "
                                + "com uma senha forte antes de iniciar. A senha fixa de desenvolvimento "
                                + "só é permitida com o perfil Spring 'dev'."
                );
            }

            if (userRepository.existsByEmail(adminEmail)) {
                return;
            }

            User admin = new User();
            admin.setCodigo(generateCode());
            admin.setNome("Administrador Kubata");
            admin.setEmail(adminEmail);
            admin.setPassword(passwordEncoder.encode(adminPassword));
            admin.setRole(Role.ADMIN);
            admin.setSuperadmin(true);
            admin.setActive(true);
            admin.setPasswordProvisoria(true);
            admin.setPasswordChangedAt(null);
            userRepository.save(admin);

            log.info("Conta inicial SUPERADMIN criada para {}. A alteração da senha será obrigatória no primeiro acesso.", adminEmail);
        };
    }

    private String generateCode() {
        String code;
        do {
            code = "USR-" + java.util.UUID.randomUUID()
                    .toString()
                    .substring(0, 8)
                    .toUpperCase(java.util.Locale.ROOT);
        } while (userRepository.existsByCodigoIgnoreCase(code));
        return code;
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }
}
