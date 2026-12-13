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
 * The named entry must be present unless {@link #matchIfMissing()} is {@code true}. When {@link #havingValue()}
 * is set, a present entry must equal that value, ignoring case. An empty {@code havingValue} accepts any
 * present value, including {@code false}. {@code matchIfMissing} does not override a value that does not match.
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
     * The name of the configuration entry to test.
     *
     * @return the entry name
     */
    String name();

    /**
     * The value the entry has to have. An empty value accepts any present value, including {@code false}.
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
