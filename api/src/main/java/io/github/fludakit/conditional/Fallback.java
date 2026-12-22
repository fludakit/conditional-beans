package io.github.fludakit.conditional;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a scoped bean or producer as a fallback for single-valued injection.
 * Like Spring's {@code @Fallback}, this marker changes preference, not registration.
 * <p>
 * If a single regular bean matches the required type and qualifiers alongside
 * one or more fallbacks, inject the regular bean. Otherwise normal CDI resolution
 * applies, including ambiguity between multiple fallback beans when no regular
 * bean matches. Conditions on each candidate still apply.
 * <p>
 * Fallbacks remain available by their other types and qualifiers and through
 * {@link jakarta.enterprise.inject.Instance} iteration. The extensions cannot
 * change CDI's programmatic resolution rules for {@code Instance.get()}.
 *
 * @see io.github.fludakit.conditional.builtin.ConditionalOnMissingBean
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.FIELD })
public @interface Fallback {
}
