package io.github.fludakit.conditional.builtin;

import io.github.fludakit.conditional.Condition;
import io.github.fludakit.conditional.ConditionContext;

import java.util.Optional;

/**
 * The condition behind {@link ConditionalOnProperty}.
 */
public final class OnPropertyCondition implements Condition<ConditionalOnProperty> {

    @Override
    public boolean matches(ConditionContext context, ConditionalOnProperty annotation) {
        String[] names = annotation.name();
        if (names.length == 0) {
            return false;
        }
        String expected = annotation.havingValue();
        for (String name : names) {
            Optional<String> value = context.getProperty(name);
            if (value.isEmpty()) {
                if (!annotation.matchIfMissing()) {
                    return false;
                }
                continue;
            }
            if (!expected.isEmpty() && !value.get().equalsIgnoreCase(expected)) {
                return false;
            }
        }
        return true;
    }
}
