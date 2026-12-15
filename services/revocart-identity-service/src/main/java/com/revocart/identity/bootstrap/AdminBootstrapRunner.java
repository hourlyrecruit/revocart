package com.revocart.identity.bootstrap;

import com.revocart.identity.dto.request.BootstrapAdminRequest;
import com.revocart.identity.exception.BootstrapException;
import com.revocart.identity.service.AdminBootstrapService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * One-time administrator bootstrap.
 *
 * <p>Runs only when the operator starts the service with {@code --bootstrap-admin}.
 * Credentials come from environment variables only. Normal startup does nothing.
 * The process exits after the attempt so the service never keeps running in bootstrap mode.</p>
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    public static final String BOOTSTRAP_FLAG = "bootstrap-admin";
    public static final String ENV_EMAIL = "REVOCART_BOOTSTRAP_ADMIN_EMAIL";
    public static final String ENV_PASSWORD = "REVOCART_BOOTSTRAP_ADMIN_PASSWORD";
    public static final String ENV_FULL_NAME = "REVOCART_BOOTSTRAP_ADMIN_FULL_NAME";

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final AdminBootstrapService adminBootstrapService;
    private final ConfigurableApplicationContext applicationContext;
    private final Environment environment;

    public AdminBootstrapRunner(AdminBootstrapService adminBootstrapService,
                                ConfigurableApplicationContext applicationContext,
                                Environment environment) {
        this.adminBootstrapService = adminBootstrapService;
        this.applicationContext = applicationContext;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!args.containsOption(BOOTSTRAP_FLAG)) {
            return;
        }

        final int exitCode = runBootstrap();

        if (Boolean.parseBoolean(
                environment.getProperty("revocart.identity.bootstrap.exit-on-complete", "true"))) {
            System.exit(SpringApplication.exit(applicationContext, () -> exitCode));
        }
    }

    private int runBootstrap() {
        try {
            UUID adminId = adminBootstrapService.bootstrap(new BootstrapAdminRequest(
                    environment.getProperty(ENV_EMAIL),
                    environment.getProperty(ENV_PASSWORD),
                    environment.getProperty(ENV_FULL_NAME)
            ));
            log.info("Administrator bootstrap finished successfully. userId={}", adminId);
            return 0;
        } catch (BootstrapException ex) {
            log.error("Administrator bootstrap refused or failed: {}", ex.getMessage());
            return 1;
        } catch (Exception ex) {
            log.error("Administrator bootstrap failed: {}", ex.getClass().getSimpleName());
            return 1;
        }
    }
}
