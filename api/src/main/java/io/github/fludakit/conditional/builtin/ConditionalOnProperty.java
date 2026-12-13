package io.github.fludakit.conditional.builtin;

import io.github.fludakit.conditional.Conditional;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Activates the annotated element when a configuration property matches.
 * <p>
 * Property lookup is delegated to {@link io.github.fludakit.conditional.ConditionContext#getProperty(String)}.
 * Every name in {@link #name()} must match. There is no prefix; write the full name of each entry. An entry
 * must be present unless {@link #matchIfMissing()} is {@code true}. When {@link #havingValue()} is set, a
 * present entry must equal that value, ignoring case. An empty {@code havingValue} matches any present value
 * except {@code false}, also ignoring case. {@code matchIfMissing} does not override a value that does not
 * match.
 * </p>
 *
 * @see ConditionalOnMissingProperty
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.FIELD, ElementType.ANNOTATION_TYPE })
@Conditional(OnPropertyCondition.class)

public @interface ConditionalOnProperty {

    /**
     * The names of the configuration entries to test.
     * <p>
     * Every named entry has to match. A single name can be written as {@code name = "app.country"}.
     * </p>
     *
     * @return the entry names
     */
    String[] name();

    /**
     * The value each present entry has to have. When this is empty, a present entry matches unless its value
     * is {@code false}, ignoring case. Set this to {@code "false"} when that value should match.
     *
     * @return the expected value
     */
    String havingValue() default "";

    /**
     * Whether a missing entry matches.
     * <p>
     * The default is {@code false}, so a missing entry disables the element. Set this to {@code true} to keep
     * the element when the entry is absent. This applies only when the entry is absent; a present entry is
     * still compared with {@link #havingValue()}.
     * </p>
     *
     * @return {@code true} when a missing entry should match
     */
    boolean matchIfMissing() default false;
}
