package io.github.fludakit.conditional.full;

import io.github.fludakit.conditional.builtin.ConditionalOnClass;
import io.github.fludakit.conditional.builtin.ConditionalOnMissingClass;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.spi.BeanManager;
import jakarta.inject.Inject;
import org.jboss.weld.junit5.WeldInitiator;
import org.jboss.weld.junit5.WeldJunit5Extension;
import org.jboss.weld.junit5.WeldSetup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The built-in class conditions decide which beans are part of the deployment.
 */
@ExtendWith(WeldJunit5Extension.class)
class BuiltInClassConditionTest {

    /** Enabled, the class is on the classpath. */
    @ApplicationScoped
    @ConditionalOnClass(name = "java.lang.String")
    public static class PresentClassBean {
    }

    /** Enabled, the class literal is on the classpath. */
    @ApplicationScoped
    @ConditionalOnClass(String.class)
    public static class PresentClassLiteralBean {
    }

    /** Disabled, the class is not on the classpath. */
    @ApplicationScoped
    @ConditionalOnClass(name = "com.github.fludakit.NotOnTheClasspath")
    public static class MissingClassBean {
    }

    /** Disabled, one of the two required classes is absent. */
    @ApplicationScoped
    @ConditionalOnClass(value = String.class, name = "com.github.fludakit.NotOnTheClasspath")
    public static class MixedClassBean {
    }

    /** Enabled, the class is not on the classpath. */
    @ApplicationScoped
    @ConditionalOnMissingClass(name = "com.github.fludakit.NotOnTheClasspath")
    public static class MissingClassAllowedBean {
    }

    /** Enabled, Spring's positional {@code value} form names a class that is absent. */
    @ApplicationScoped
    @ConditionalOnMissingClass("com.github.fludakit.NotOnTheClasspath")
    public static class MissingClassValueBean {
    }

    /** Disabled, the class is on the classpath. */
    @ApplicationScoped
    @ConditionalOnMissingClass(name = "java.lang.String")
    public static class PresentClassRejectedBean {
    }

    /** Disabled, {@code value} is absent but {@code name} is present. */
    @ApplicationScoped
    @ConditionalOnMissingClass(value = "com.github.fludakit.NotOnTheClasspath", name = "java.lang.String")
    public static class MixedMissingClassBean {
    }

    @WeldSetup
    WeldInitiator weld = WeldInitiator.from(
            FullConditionalExtension.class,
            PresentClassBean.class,
            PresentClassLiteralBean.class,
            MissingClassBean.class,
            MixedClassBean.class,
            MissingClassAllowedBean.class,
            MissingClassValueBean.class,
            PresentClassRejectedBean.class,
            MixedMissingClassBean.class).build();

    @Inject
    BeanManager beanManager;

    @Test
    void theClasspathDecidesWhichBeansAreDeployed() {
        assertThat(beanManager.getBeans(PresentClassBean.class)).hasSize(1);
        assertThat(beanManager.getBeans(PresentClassLiteralBean.class)).hasSize(1);
        assertThat(beanManager.getBeans(MissingClassBean.class)).isEmpty();
        assertThat(beanManager.getBeans(MixedClassBean.class)).isEmpty();
        assertThat(beanManager.getBeans(MissingClassAllowedBean.class)).hasSize(1);
        assertThat(beanManager.getBeans(MissingClassValueBean.class)).hasSize(1);
        assertThat(beanManager.getBeans(PresentClassRejectedBean.class)).isEmpty();
        assertThat(beanManager.getBeans(MixedMissingClassBean.class)).isEmpty();
    }
}
