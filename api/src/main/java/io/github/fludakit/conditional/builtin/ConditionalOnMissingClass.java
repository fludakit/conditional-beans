package io.github.fludakit.conditional.builtin;

import io.github.fludakit.conditional.Conditional;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Enables a bean only when the named classes are <em>not</em> available to the deployment.
 * <p>
 * Every class named by {@link #value()} and {@link #name()} has to be absent. {@code value} is the attribute
 * Spring's {@code @ConditionalOnMissingClass} declares, so
 * {@code @ConditionalOnMissingClass("com.example.OptionalIntegration")} is that form. {@code name} names the
 * same kind of entry. There is no class-literal attribute: a class that can be written as a literal is on
 * the classpath, so it cannot be absent. Spring's annotation is names only for the same reason.
 * </p>
 *
 * <pre>{@code
 * @ApplicationScoped
 * @ConditionalOnMissingClass("com.example.OptionalIntegration")
 * public class StandaloneIntegrationBean {
 * }
 * }</pre>
 *
 * @see ConditionalOnClass
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.FIELD, ElementType.ANNOTATION_TYPE })
@Conditional(OnMissingClassCondition.class)

public @interface ConditionalOnMissingClass {

    /**
     * Fully qualified names of classes that must be absent.
     * <p>
     * This is the attribute Spring's {@code @ConditionalOnMissingClass} declares.
     * </p>
     *
     * @return the class names that must be absent
     */
    String[] value() default {};

    /**
     * Fully qualified names of classes that must be absent.
     * <p>
     * The same kind of entry as {@link #value()}. Every name in either attribute has to be absent.
     * </p>
     *
     * @return the class names that must be absent
     */
    String[] name() default {};
}
