package io.github.fludakit.conditional.builtin;

import io.github.fludakit.conditional.Conditional;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Activates the annotated element when every named configuration entry matches.
 * <p>
 * Each name is resolved by {@link io.github.fludakit.conditional.ConditionContext#getProperty(String)}, in
 * this order:
 * </p>
 * <ol>
 * <li>the system property of that name;</li>
 * <li>the environment variable of that name;</li>
 * <li>when the name contains a dot, the environment variable formed by replacing each dot with {@code _} and
 * upper-casing the result, so {@code app.country} also reads {@code APP_COUNTRY}.</li>
 * </ol>
 * <p>
 * Write the full name of each entry. The same {@link #havingValue()} and {@link #matchIfMissing()} apply to
 * every name, and every name has to match. An empty {@link #name()} list does not match.
 * </p>
 * <p>
 * One name matches by these rules:
 * </p>
 * <ul>
 * <li>A missing entry matches only when {@code matchIfMissing} is {@code true}.</li>
 * <li>A present entry is compared with {@code havingValue}. {@code matchIfMissing} applies only to a missing
 * entry.</li>
 * <li>Comparison ignores case and does not trim. {@code "false"} equals {@code "FALSE"}. {@code "false "}
 * does not equal {@code "false"}.</li>
 * <li>When {@code havingValue} is empty, a present entry matches unless its value is {@code false}.
 * {@code true}, {@code 0}, {@code yes}, and an empty string match. {@code FALSE} does not.</li>
 * <li>When {@code havingValue} is set, the present value must equal it. Set {@code havingValue = "false"}
 * when the value {@code false} should match.</li>
 * </ul>
 * <p>
 * An empty string is a present value. Together with every other {@link io.github.fludakit.conditional.Conditional}
 * on the element, this condition has to match.
 * </p>
 *
 * <pre>{@code
 * @ApplicationScoped
 * @ConditionalOnProperty(name = "app.country", havingValue = "CN", matchIfMissing = true)
 * public class DefaultChinaTaxCalculator implements TaxCalculator {
 * }
 * }</pre>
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
     * Every name has to match under the rules of this annotation. A single name can be written as
     * {@code name = "app.country"}. An empty list does not match.
     * </p>
     *
     * @return the entry names
     */
    String[] name();

    /**
     * The value each present entry has to have, compared ignoring case.
     * <p>
     * An empty value matches any present value except {@code false}. Set this to {@code "false"} when that
     * value should match. The same value applies to every name.
     * </p>
     *
     * @return the expected value
     */
    String havingValue() default "";

    /**
     * Whether a missing entry matches.
     * <p>
     * The default is {@code false}, so a missing entry disables the element. Set this to {@code true} to keep
     * the element when the entry is absent. A present entry is still compared with {@link #havingValue()}.
     * </p>
     *
     * @return {@code true} when a missing entry should match
     */
    boolean matchIfMissing() default false;
}
