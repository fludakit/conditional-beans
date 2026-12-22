package io.github.fludakit.conditional.full;

import io.github.fludakit.conditional.builtin.ConditionalOnBean;
import io.github.fludakit.conditional.builtin.ConditionalOnMissingBean;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.spi.BeanManager;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import org.jboss.weld.junit5.WeldInitiator;
import org.jboss.weld.junit5.WeldJunit5Extension;
import org.jboss.weld.junit5.WeldSetup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code name} matches the CDI bean name from {@code @Named}.
 */
@ExtendWith(WeldJunit5Extension.class)
class BeanNameConditionTest {

    /** A bean named {@code paymentService}. */
    @ApplicationScoped
    @Named("paymentService")
    public static class PaymentService {
    }

    /** A bean whose name is the default CDI name, {@code auditLog}. */
    @ApplicationScoped
    @Named
    public static class AuditLog {
    }

    /** Enabled, the named bean is present. */
    @ApplicationScoped
    @ConditionalOnBean(name = "paymentService")
    public static class NeedsPayment {
    }

    /** Disabled, no bean has that name. */
    @ApplicationScoped
    @ConditionalOnBean(name = "missingService")
    public static class NeedsMissingName {
    }

    /** Enabled, the default name of {@link AuditLog} is present. */
    @ApplicationScoped
    @ConditionalOnBean(name = "auditLog")
    public static class NeedsAuditLog {
    }

    /** Enabled, no bean has that name. */
    @ApplicationScoped
    @ConditionalOnMissingBean(name = "missingService")
    public static class WithoutMissingName {
    }

    /** Disabled, a bean has that name. */
    @ApplicationScoped
    @ConditionalOnMissingBean(name = "paymentService")
    public static class WithoutPayment {
    }

    @WeldSetup
    WeldInitiator weld = WeldInitiator.from(
            FullConditionalExtension.class,
            PaymentService.class,
            AuditLog.class,
            NeedsPayment.class,
            NeedsMissingName.class,
            NeedsAuditLog.class,
            WithoutMissingName.class,
            WithoutPayment.class).build();

    @Inject
    BeanManager beanManager;

    @Test
    void aBeanNameDecidesWhichBeansAreDeployed() {
        assertThat(beanManager.getBeans(NeedsPayment.class)).hasSize(1);
        assertThat(beanManager.getBeans(NeedsMissingName.class)).isEmpty();
        assertThat(beanManager.getBeans(NeedsAuditLog.class)).hasSize(1);
        assertThat(beanManager.getBeans(WithoutMissingName.class)).hasSize(1);
        assertThat(beanManager.getBeans(WithoutPayment.class)).isEmpty();
    }
}
