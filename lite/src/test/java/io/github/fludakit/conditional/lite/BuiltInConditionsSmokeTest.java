package io.github.fludakit.conditional.lite;

import io.github.fludakit.conditional.builtin.ConditionalOnBean;
import io.github.fludakit.conditional.builtin.ConditionalOnClass;
import io.github.fludakit.conditional.builtin.ConditionalOnMissingBean;
import io.github.fludakit.conditional.builtin.ConditionalOnMissingClass;
import io.github.fludakit.conditional.builtin.ConditionalOnMissingProperty;
import io.github.fludakit.conditional.builtin.ConditionalOnProperty;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.se.SeContainer;
import jakarta.inject.Qualifier;
import org.jboss.weld.bootstrap.spi.BeanDiscoveryMode;
import org.jboss.weld.environment.se.Weld;
import org.junit.jupiter.api.Test;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Smoke tests for all six built-in conditional annotations in the CDI Lite (BCE) path.
 */
class BuiltInConditionsSmokeTest {

    @ApplicationScoped
    public static class MarkerBean {
    }

    public static class MissingType {
    }

    @ApplicationScoped
    @ConditionalOnProperty(name = "lite.smoke.enabled", havingValue = "true")
    public static class PropertyMatchBean {
    }

    @ApplicationScoped
    @ConditionalOnProperty(name = "lite.smoke.optional", matchIfMissing = true)
    public static class MatchIfMissingBean {
    }

    @ApplicationScoped
    @ConditionalOnProperty(name = "lite.smoke.enabled", havingValue = "false", matchIfMissing = true)
    public static class MatchIfMissingMismatchBean {
    }

    @ApplicationScoped
    @ConditionalOnMissingProperty(name = "lite.smoke.missing")
    public static class MissingPropertyBean {
    }

    @ApplicationScoped
    @ConditionalOnClass(name = "java.lang.String")
    public static class ClassPresentBean {
    }

    @ApplicationScoped
    @ConditionalOnClass(String.class)
    public static class ClassLiteralBean {
    }

    @ApplicationScoped
    @ConditionalOnMissingClass(name = "com.example.definitely.missing.LiteSmokeMissingClass")
    public static class MissingClassBean {
    }

    @ApplicationScoped
    @ConditionalOnBean(MarkerBean.class)
    public static class BeanPresentBean {
    }

    @ApplicationScoped
    @ConditionalOnMissingBean(MissingType.class)
    public static class BeanMissingBean {
    }

    /** A qualifier that replaces {@code @Default}. */
    @Qualifier
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Blue {
    }

    /** The type produced when the qualified bean is visible. */
    public static class Produced {
    }

    /**
     * A bean that carries {@link Blue} and therefore has no {@code @Default}. The producer is declared on
     * this class, so the class is recorded before the condition runs.
     */
    @ApplicationScoped
    @Blue
    public static class QualifiedMarker {

        @Produces
        @ApplicationScoped
        @ConditionalOnBean(QualifiedMarker.class)
        public Produced produced() {
            return new Produced();
        }
    }

    @Test
    void propertyAndClassBuiltins() {
        System.setProperty("lite.smoke.enabled", "true");
        try (SeContainer container = container()) {
            assertThat(container.getBeanContainer().getBeans(PropertyMatchBean.class)).hasSize(1);
            var matchIfMissing = container.getBeanContainer().getBeans(MatchIfMissingBean.class);
            assertThat(matchIfMissing).hasSize(1);
            assertThat(matchIfMissing.iterator().next().getScope()).isEqualTo(ApplicationScoped.class);
            // Weld keeps a discovered class after its annotations are removed, as a @Dependent bean.
            var mismatch = container.getBeanContainer().getBeans(MatchIfMissingMismatchBean.class);
            assertThat(mismatch).hasSize(1);
            assertThat(mismatch.iterator().next().getScope()).isEqualTo(Dependent.class);
            assertThat(container.getBeanContainer().getBeans(MissingPropertyBean.class)).hasSize(1);
            assertThat(container.getBeanContainer().getBeans(ClassPresentBean.class)).hasSize(1);
            assertThat(container.getBeanContainer().getBeans(ClassLiteralBean.class)).hasSize(1);
            assertThat(container.getBeanContainer().getBeans(MissingClassBean.class)).hasSize(1);
        } finally {
            System.clearProperty("lite.smoke.enabled");
        }
    }

    @Test
    void beanBuiltins() {
        try (SeContainer container = container()) {
            assertThat(container.getBeanContainer().getBeans(MarkerBean.class)).hasSize(1);
            assertThat(container.getBeanContainer().getBeans(BeanPresentBean.class)).hasSize(1);
            assertThat(container.getBeanContainer().getBeans(BeanMissingBean.class)).hasSize(1);
        }
    }

    /** A bean that requires the qualified marker. */
    @ApplicationScoped
    @ConditionalOnBean(value = QualifiedMarker.class, qualifier = Blue.class)
    public static class NeedsBlueMarker {
    }

    /** A bean named {@code litePayment}. */
    @ApplicationScoped
    @jakarta.inject.Named("litePayment")
    public static class NamedPayment {
    }

    /** Enabled, the named bean is present. */
    @ApplicationScoped
    @ConditionalOnBean(name = "litePayment")
    public static class NeedsNamedPayment {
    }

    @Test
    void aBeanNameMatchesTheNamedBean() {
        try (SeContainer container = new Weld()
                .disableDiscovery()
                .setBeanDiscoveryMode(BeanDiscoveryMode.ANNOTATED)
                .setClassLoader(Thread.currentThread().getContextClassLoader())
                .addBeanClass(NamedPayment.class)
                .addBeanClass(NeedsNamedPayment.class)
                .initialize()) {
            var beans = container.getBeanContainer().getBeans(NeedsNamedPayment.class);
            assertThat(beans).hasSize(1);
            assertThat(beans.iterator().next().getScope()).isEqualTo(ApplicationScoped.class);
        }
    }

    @Test
    void aQualifierListMatchesTheQualifiedBean() {
        try (SeContainer container = new Weld()
                .disableDiscovery()
                .setBeanDiscoveryMode(BeanDiscoveryMode.ANNOTATED)
                .setClassLoader(Thread.currentThread().getContextClassLoader())
                .addBeanClass(QualifiedMarker.class)
                .addBeanClass(NeedsBlueMarker.class)
                .initialize()) {
            var beans = container.getBeanContainer().getBeans(NeedsBlueMarker.class);
            assertThat(beans).hasSize(1);
            assertThat(beans.iterator().next().getScope()).isEqualTo(ApplicationScoped.class);
        }
    }

    @Test
    void anEmptyQualifierListMatchesAQualifiedBean() {
        try (SeContainer container = new Weld()
                .disableDiscovery()
                .setBeanDiscoveryMode(BeanDiscoveryMode.ANNOTATED)
                .setClassLoader(Thread.currentThread().getContextClassLoader())
                .addBeanClass(QualifiedMarker.class)
                .initialize()) {
            var produced = container.getBeanContainer().getBeans(Produced.class);
            assertThat(produced).hasSize(1);
            assertThat(produced.iterator().next().getScope()).isEqualTo(ApplicationScoped.class);
        }
    }

    private static SeContainer container() {
        return new Weld()
                .disableDiscovery()
                .setBeanDiscoveryMode(BeanDiscoveryMode.ANNOTATED)
                .setClassLoader(Thread.currentThread().getContextClassLoader())
                .packages(BuiltInConditionsSmokeTest.class)
                .initialize();
    }
}
