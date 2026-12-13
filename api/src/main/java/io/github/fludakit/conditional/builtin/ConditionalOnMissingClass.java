package io.github.fludakit.conditional.builtin;

import io.github.fludakit.conditional.Conditional;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Activates the annotated element when every named class is absent from the deployment.
 * <p>
 * A class is absent when {@link io.github.fludakit.conditional.ConditionContext#hasClass(String...)} cannot
 * load it by name. The attribute is a name: a class literal would be loaded when the annotation is read, and
 * a class that can be written that way is on the classpath. Spring names this attribute {@code value}. This
 * annotation uses {@code name}, the same attribute {@link ConditionalOnClass} uses for a class that may be
 * absent.
 * </p>
 * <ul>
 * <li>Every name in {@link #name()} must fail to load. One class that loads fails the condition.</li>
 * <li>An empty name list matches, because no named class is present.</li>
 * </ul>
 * <p>
 * Together with every other {@link io.github.fludakit.conditional.Conditional} on the element, this condition
 * has to match.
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
     * <p>
     * Every name must fail to load. An empty list matches.
     * </p>
     *
     * @return the class names that must be absent
     */
    String[] name();
}
