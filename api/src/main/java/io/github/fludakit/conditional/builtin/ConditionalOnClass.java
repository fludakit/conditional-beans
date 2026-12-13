package io.github.fludakit.conditional.builtin;

import io.github.fludakit.conditional.Conditional;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Activates the annotated element when every listed class is available to the deployment.
 * <p>
 * {@link #value()} takes class literals. {@link #name()} takes fully qualified names. A class is present when
 * {@link io.github.fludakit.conditional.ConditionContext#hasClass(String...)} can load it by name without
 * initializing it.
 * </p>
 * <ul>
 * <li>Every literal and every name must be present. The two lists are one check.</li>
 * <li>Either list may be empty. When both are empty, the condition matches.</li>
 * <li>A class literal is loaded when the annotation is read, including when this annotation is a
 * meta-annotation. {@code value} is safe only when that class is on the classpath. A missing literal throws
 * {@link java.lang.TypeNotPresentException} before the condition runs. A class that may be absent is named
 * with {@code name}.</li>
 * </ul>
 * <p>
 * Together with every other {@link io.github.fludakit.conditional.Conditional} on the element, this condition
 * has to match.
 * </p>
 *
 * <pre>{@code
 * @ApplicationScoped
 * @ConditionalOnClass(name = "com.example.OptionalIntegration")
 * public class OptionalIntegrationBean {
 * }
 * }</pre>
 *
 * @see ConditionalOnMissingClass
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.FIELD, ElementType.ANNOTATION_TYPE })
@Conditional(OnClassCondition.class)

public @interface ConditionalOnClass {

    /**
     * Classes that must be present.
     * <p>
     * Each literal is loaded when the annotation is read, so each class has to be on the classpath. A class
     * that may be absent is named with {@link #name()}. An empty list adds nothing to the check.
     * </p>
     *
     * @return the classes that must be present
     */
    Class<?>[] value() default {};

    /**
     * Fully qualified names of classes that must be present.
     * <p>
     * Each name is loaded while the condition runs, so a missing class fails the condition. A class literal
     * is named with {@link #value()}. An empty list adds nothing to the check.
     * </p>
     *
     * @return the class names that must be present
     */
    String[] name() default {};
}
