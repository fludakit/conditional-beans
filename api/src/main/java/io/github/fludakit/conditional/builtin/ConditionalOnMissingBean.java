package io.github.fludakit.conditional.builtin;

import io.github.fludakit.conditional.Conditional;

import java.lang.annotation.Annotation;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Activates the annotated element when none of the named types has a matching bean.
 * <p>
 * The condition matches when every type in {@link #value()} has no bean that satisfies
 * {@link #qualifiers()}. One matching bean fails the condition. An empty type list matches. The element
 * under test is left out of the lookup. Another bean of the same type still counts as present.
 * </p>
 * <p>
 * Type and qualifier matching are the same as {@link ConditionalOnBean}. A subtype counts. A producer is a
 * bean of the type it produces. {@code @Typed} restricts the types, and {@code Object} remains one of them.
 * An empty qualifier list matches by type, including a bean that carries only a custom qualifier. A
 * non-empty list matches a bean that carries every listed qualifier. {@code @Any} may be listed, because
 * every bean has it. {@code @Default} is present when the bean has no qualifier other than {@code @Named}.
 * {@code @Named} is not part of the match.
 * </p>
 * <p>
 * The lookup uses the potential bean set. Declaration order does not change the answer. A bean disabled by
 * its own condition still counts as present, so it still makes this condition fail.
 * </p>
 * <p>
 * CDI Full reads that set once, after every candidate has been collected. CDI Lite reads discovered classes
 * first. On that first read a qualifier list matches nothing, and a producer is visible only as its
 * declaring class, so a missing-bean condition that asks for a qualifier or for a produced type matches.
 * A condition that matched is checked again after beans are registered. When a bean is present then,
 * validation reports an error.
 * </p>
 * <p>
 * Together with every other {@link io.github.fludakit.conditional.Conditional} on the element, this condition
 * has to match.
 * </p>
 *
 * <pre>{@code
 * @ApplicationScoped
 * @ConditionalOnMissingBean(PaymentService.class)
 * public class PaymentServiceConfiguration {
 * }
 * }</pre>
 *
 * @see ConditionalOnBean
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.FIELD, ElementType.ANNOTATION_TYPE })
@Conditional(OnMissingBeanCondition.class)

public @interface ConditionalOnMissingBean {

    /**
     * Bean types that must be absent.
     * <p>
     * Every type must have no matching bean. The same {@link #qualifiers()} apply to each type. An empty
     * list matches.
     * </p>
     *
     * @return the bean types that must be absent
     */
    Class<?>[] value();

    /**
     * Qualifier types a bean must carry to count as present.
     * <p>
     * An empty list matches by type, so any bean of the type makes this condition fail. Otherwise only a
     * bean that carries every listed qualifier counts. {@code @Any}, {@code @Default}, and {@code @Named}
     * follow the rules on this annotation.
     * </p>
     *
     * @return the qualifier types that select a present bean
     */
    Class<? extends Annotation>[] qualifiers() default {};
}
