package io.github.fludakit.conditional.full;

import io.github.fludakit.conditional.Conditional;
import io.github.fludakit.conditional.Fallback;
import io.github.fludakit.conditional.full.support.Conditions;
import io.github.fludakit.conditional.full.support.Fixtures;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.Typed;
import jakarta.enterprise.inject.spi.DeploymentException;
import jakarta.inject.Inject;
import org.jboss.weld.environment.se.Weld;
import org.jboss.weld.environment.se.WeldContainer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FallbackTest {

    interface Service {
        String name();
    }

    @ApplicationScoped
    @Fallback
    public static class DefaultService implements Service {
        public String name() {
            return "default";
        }
    }

    @Dependent
    public static class CustomService implements Service {
        public String name() {
            return "custom";
        }
    }

    @Dependent
    @Fixtures.Blue
    public static class BlueService extends CustomService {
    }

    @Dependent
    @Fixtures.Blue
    @Fallback
    public static class BlueDefault extends DefaultService {
    }

    @Dependent
    public static class QualifiedClient {
        @Inject
        @Fixtures.Blue
        Service blue;

        @Inject
        Service plain;
    }

    @Dependent
    @Alternative
    @Priority(100)
    @Fallback
    public static class Selected extends DefaultService {
    }

    @Dependent
    public static class Client {
        @Inject
        Service service;

        @Inject
        Instance<Service> services;
    }

    @Dependent
    public static class LabelClient {
        final String label;

        @Inject
        LabelClient(String label) {
            this.label = label;
        }
    }

    @Dependent
    @Typed(Restricted.class)
    public static class Restricted extends CustomService {
    }

    @Dependent
    @Alternative
    public static class Unselected extends CustomService {
    }

    @Dependent
    @Conditional(Conditions.AlwaysFalse.class)
    public static class Disabled extends CustomService {
        @Produces
        Service service = () -> "disabled";
    }

    @Dependent
    public static class Defaults {
        @Produces
        @Fallback
        Service service() {
            return () -> "method";
        }

        @Produces
        @Fallback
        String label = "field";

        @Produces
        @Fallback
        @Conditional(Conditions.AlwaysFalse.class)
        Integer disabled = 42;
    }

    @Dependent
    public static class Overrides {
        @Produces
        Service service = () -> "override";

        @Produces
        String label() {
            return "override";
        }
    }

    @Test
    void onlyEnabledBeansMatchingTheTypeAndQualifiersCompete() {
        try (var container = start(Client.class, DefaultService.class, Disabled.class,
                Restricted.class, Unselected.class, BlueService.class)) {
            var client = container.select(Client.class).get();
            assertThat(client.service.name()).isEqualTo("default");
            assertThat(client.services).hasSize(1);
        }
    }

    @Test
    void singleInjectionPrefersRegularButBothBeansRemainAvailable() {
        try (var container = start(Client.class, DefaultService.class, CustomService.class)) {
            var client = container.select(Client.class).get();
            assertThat(client.service.name()).isEqualTo("custom");
            assertThat(client.services.stream().map(Service::name)).containsExactlyInAnyOrder("default", "custom");
            assertThat(container.getBeanManager().getBeans(Service.class)).hasSize(2);
            assertThat(container.select(DefaultService.class).get().name()).isEqualTo("default");
        }
    }

    @Test
    void preferenceIsLocalToEachQualifiedInjectionPoint() {
        try (var container = start(QualifiedClient.class, DefaultService.class, BlueService.class, BlueDefault.class)) {
            var client = container.select(QualifiedClient.class).get();
            assertThat(client.blue.name()).isEqualTo("custom");
            assertThat(client.plain.name()).isEqualTo("default");
            assertThat(container.select(Service.class, Fixtures.Blue.Literal.INSTANCE)).hasSize(2);
        }
    }

    @Test
    void explicitlySelectedAlternativeTakesPrecedence() {
        try (var container = start(Client.class, Selected.class, CustomService.class)) {
            assertThat(container.select(Client.class).get().service).isInstanceOf(Selected.class);
        }
    }

    @Test
    void producerDefaultsUseTheirDeclaredTypesAndRespectTheirOwnConditions() {
        try (var container = start(Defaults.class)) {
            assertThat(container.select(Service.class).get().name()).isEqualTo("method");
            assertThat(container.select(String.class).get()).isEqualTo("field");
            assertThat(container.select(Integer.class).isUnsatisfied()).isTrue();
        }
    }

    @Test
    void regularProducersArePreferredOverMultipleFallbacksWithoutHidingThem() {
        try (var container = start(Client.class, LabelClient.class, Defaults.class, Overrides.class, DefaultService.class)) {
            var client = container.select(Client.class).get();
            assertThat(client.service.name()).isEqualTo("override");
            assertThat(client.services.stream().map(Service::name))
                    .containsExactlyInAnyOrder("default", "method", "override");
            assertThat(container.select(LabelClient.class).get().label).isEqualTo("override");
            assertThat(container.select(String.class).stream()).containsExactlyInAnyOrder("field", "override");
        }
    }

    @Test
    void twoFallbacksLeaveAmbiguityToCdi() {
        assertThatThrownBy(() -> start(Client.class, Defaults.class, DefaultService.class))
                .isInstanceOf(DeploymentException.class).hasMessageContaining("Ambiguous");
    }

    @Test
    void twoRegularBeansLeaveAmbiguityToCdi() {
        assertThatThrownBy(() -> start(Client.class, DefaultService.class, CustomService.class, Overrides.class))
                .isInstanceOf(DeploymentException.class).hasMessageContaining("Ambiguous");
    }

    private static WeldContainer start(Class<?>... classes) {
        return new Weld().disableDiscovery().addExtension(new FullConditionalExtension())
                .addBeanClasses(classes).initialize();
    }
}
