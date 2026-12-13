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
            if (!matchesValue(value.get(), expected)) {
                return false;
            }
        }
        return true;
    }

    /**
     * A set {@code havingValue} must equal the entry, ignoring case. When it is omitted, any present value
     * matches except {@code false}, also ignoring case.
     */
    private static boolean matchesValue(String value, String expected) {
        if (!expected.isEmpty()) {
            return value.equalsIgnoreCase(expected);
        }
        return !"false".equalsIgnoreCase(value);
    }
}
