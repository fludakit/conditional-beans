package io.github.fludakit.conditional.full;

import io.github.fludakit.conditional.builtin.ConditionalOnProperty;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Stereotype;
import jakarta.enterprise.inject.spi.BeanManager;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import org.jboss.weld.junit5.WeldInitiator;
import org.jboss.weld.junit5.WeldJunit5Extension;
import org.jboss.weld.junit5.WeldSetup;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A built-in condition written on an application annotation applies to the bean that carries that annotation.
 */
@ExtendWith(WeldJunit5Extension.class)
class ComposedBuiltInConditionTest {

    @BeforeAll
    static void defineProperty() {
        System.setProperty("app.feature", "off");
    }

    @AfterAll
    static void removeProperty() {
        System.clearProperty("app.feature");
    }

    /** An application annotation that carries a built-in condition. */
    @Retention(RetentionPolicy.RUNTIME)
    @ConditionalOnProperty(name = "app.feature", havingValue = "on")
    public @interface Feature {
    }

    /** A second level of composition. */
    @Retention(RetentionPolicy.RUNTIME)
    @Feature
    public @interface AppService {
    }

    /** A stereotype that carries a built-in condition. */
    @Stereotype
    @Retention(RetentionPolicy.RUNTIME)
    @ConditionalOnProperty(name = "app.feature", havingValue = "on")
    public @interface FeatureStereotype {
    }

    /** Disabled, the composed built-in does not match. */
    @ApplicationScoped
    @Feature
    public static class FeatureBean {
    }

    /** Disabled, the built-in is two annotations away. */
    @ApplicationScoped
    @AppService
    public static class AppServiceBean {
    }

    /** Disabled, the stereotype carries a built-in that does not match. */
    @ApplicationScoped
    @FeatureStereotype
    public static class StereotypedFeatureBean {
    }

    /** A bean selected by {@code @Named}. */
    @ApplicationScoped
    @Named("feature")
    public static class NamedFeature {
    }

    /** Enabled, a bean with {@code @Named} is found when that qualifier is required. */
    @ApplicationScoped
    @io.github.fludakit.conditional.builtin.ConditionalOnBean(value = NamedFeature.class, qualifiers = Named.class)
    public static class NeedsNamedFeature {
    }

    @WeldSetup
    WeldInitiator weld = WeldInitiator.from(
            FullConditionalExtension.class,
            FeatureBean.class,
            AppServiceBean.class,
            StereotypedFeatureBean.class,
            NamedFeature.class,
            NeedsNamedFeature.class).build();

    @Inject
    BeanManager beanManager;

    @Test
    void aBuiltInOnAnApplicationAnnotationDisablesTheBean() {
        assertThat(beanManager.getBeans(FeatureBean.class)).isEmpty();
        assertThat(beanManager.getBeans(AppServiceBean.class)).isEmpty();
        assertThat(beanManager.getBeans(StereotypedFeatureBean.class)).isEmpty();
    }

    @Test
    void aNamedBeanMatchesTheNamedQualifier() {
        assertThat(beanManager.getBeans(NeedsNamedFeature.class)).hasSize(1);
    }
}
