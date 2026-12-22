package io.github.fludakit.conditional.builtin;

import io.github.fludakit.conditional.Condition;
import io.github.fludakit.conditional.ConditionContext;

/**
 * The condition behind {@link ConditionalOnMissingBean}.
 */
public final class OnMissingBeanCondition implements Condition<ConditionalOnMissingBean> {

    @Override
    public boolean matches(ConditionContext context, ConditionalOnMissingBean annotation) {
        for (String name : annotation.name()) {
            if (context.hasBean(name)) {
                return false;
            }
        }
        for (Class<?> beanType : annotation.value()) {
            if (context.hasBean(beanType, annotation.qualifier())) {
                return false;
            }
        }
        return true;
    }
}
