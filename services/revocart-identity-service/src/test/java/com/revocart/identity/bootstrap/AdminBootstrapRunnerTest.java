package com.revocart.identity.bootstrap;

import com.revocart.identity.dto.request.BootstrapAdminRequest;
import com.revocart.identity.exception.BootstrapException;
import com.revocart.identity.service.AdminBootstrapService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.ApplicationArguments;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.mock.env.MockEnvironment;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapRunnerTest {

    private static final String PASSWORD = "BootstrapPass!123";

    @Mock
    private AdminBootstrapService adminBootstrapService;
    @Mock
    private ConfigurableApplicationContext applicationContext;

    @Test
    void normalStartupDoesNothing() {
        AdminBootstrapRunner runner = runner(new MockEnvironment());
        ApplicationArguments args = arguments(false);

        runner.run(args);

        verifyNoInteractions(adminBootstrapService);
    }

    @Test
    void bootstrapFlagPassesEnvironmentCredentials() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty(AdminBootstrapRunner.ENV_EMAIL, "admin@example.com")
                .withProperty(AdminBootstrapRunner.ENV_PASSWORD, PASSWORD)
                .withProperty(AdminBootstrapRunner.ENV_FULL_NAME, "Root Admin")
                .withProperty("revocart.identity.bootstrap.exit-on-complete", "false");
        when(adminBootstrapService.bootstrap(any(BootstrapAdminRequest.class))).thenReturn(UUID.randomUUID());

        runner(environment).run(arguments(true));

        ArgumentCaptor<BootstrapAdminRequest> captor = ArgumentCaptor.forClass(BootstrapAdminRequest.class);
        verify(adminBootstrapService).bootstrap(captor.capture());
        assertThat(captor.getValue().email()).isEqualTo("admin@example.com");
        assertThat(captor.getValue().password()).isEqualTo(PASSWORD);
        assertThat(captor.getValue().fullName()).isEqualTo("Root Admin");
    }

    @Test
    void refusalDoesNotThrowOutOfTheRunner() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty(AdminBootstrapRunner.ENV_EMAIL, "admin@example.com")
                .withProperty(AdminBootstrapRunner.ENV_PASSWORD, PASSWORD)
                .withProperty("revocart.identity.bootstrap.exit-on-complete", "false");
        when(adminBootstrapService.bootstrap(any(BootstrapAdminRequest.class)))
                .thenThrow(new BootstrapException("An administrator account already exists. Bootstrap refused."));

        runner(environment).run(arguments(true));

        verify(adminBootstrapService).bootstrap(any(BootstrapAdminRequest.class));
    }

    private AdminBootstrapRunner runner(MockEnvironment environment) {
        return new AdminBootstrapRunner(adminBootstrapService, applicationContext, environment);
    }

    private ApplicationArguments arguments(boolean bootstrap) {
        ApplicationArguments args = mock(ApplicationArguments.class);
        when(args.containsOption(AdminBootstrapRunner.BOOTSTRAP_FLAG)).thenReturn(bootstrap);
        return args;
    }
}
