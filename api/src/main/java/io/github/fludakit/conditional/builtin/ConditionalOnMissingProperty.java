package io.github.fludakit.conditional.builtin;

import io.github.fludakit.conditional.Conditional;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Activates the annotated element when every named configuration entry is absent.
 * <p>
 * Each name is resolved the same way as {@link ConditionalOnProperty}: the system property, then the
 * environment variable of that name, then the relaxed {@code APP_COUNTRY} form of a dotted name. A resolved
 * value of any kind is present, including {@code false} and an empty string.
 * </p>
 * <ul>
 * <li>Every name in {@link #name()} must be absent. One present name fails the condition.</li>
 * <li>An empty name list matches, because no entry is present.</li>
 * </ul>
 * <p>
 * Together with every other {@link io.github.fludakit.conditional.Conditional} on the element, this condition
 * has to match.
 * </p>
 *
 * <pre>{@code
 * @ApplicationScoped
 * @ConditionalOnMissingProperty(name = "app.country")
 * public class UnconfiguredTaxCalculator implements TaxCalculator {
 * }
 * }</pre>
 *
 * @see ConditionalOnProperty
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.FIELD, ElementType.ANNOTATION_TYPE })
@Conditional(OnMissingPropertyCondition.class)

public @interface ConditionalOnMissingProperty {

    /**
     * The names of the configuration entries that have to be absent.
     * <p>
     * Every name must fail to resolve. An empty list matches.
     * </p>
     *
     * @return the entry names
     */
    String[] name();
}
