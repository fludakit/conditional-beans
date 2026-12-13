package io.github.fludakit.conditional.builtin;

import io.github.fludakit.conditional.Conditional;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Enables a bean only when the given classes are available to the deployment.
 * <p>
 * Every class in {@link #name()} and {@link #classes()} has to be on the classpath. {@code name} takes fully
 * qualified names. {@code classes} takes class literals. Spring puts the literals in {@code value}. CDI has no
 * alias annotation, so the literal attribute is named {@code classes}.
 * </p>
 * <p>
 * A class literal is loaded when the annotation is read, so {@code classes} is safe only when that class is on
 * the classpath. A class that may be absent is named with {@link #name()}. Reading a missing literal throws
 * {@link java.lang.TypeNotPresentException}. Spring can put an absent class in {@code value} because it reads
 * the annotation bytecode without loading the class. Use {@code name} when this annotation is a
 * meta-annotation as well.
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
     * Fully qualified names of classes that must be present.
     * <p>
     * Use this when a class may be absent. A class literal is named with {@link #classes()}.
     * </p>
     *
     * @return the class names that must be present
     */
    String[] name() default {};

    /**
     * Classes that must be present.
     * <p>
     * Safe when each class is on the classpath. A class that may be absent is named with {@link #name()}.
     * </p>
     *
     * @return the classes that must be present
     */
    Class<?>[] classes() default {};
}
