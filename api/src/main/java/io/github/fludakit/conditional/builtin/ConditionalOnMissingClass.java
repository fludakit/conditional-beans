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
 * Every class named by {@link #name()} has to be absent. The attribute is a name, not a class literal: a
 * literal is loaded when the annotation is read, so a class that can be written that way is on the classpath.
 * Spring's {@code @ConditionalOnMissingClass} uses {@code value} for these names. CDI has no alias annotation,
 * so this attribute is {@code name}, the same attribute {@link ConditionalOnClass} uses for a class that may
 * be absent.
 * </p>
 *
 * <pre>{@code
 * @ApplicationScoped
 * @ConditionalOnMissingClass(name = "com.example.OptionalIntegration")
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
     *
     * @return the class names that must be absent
     */
    String[] name();
}
