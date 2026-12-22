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
 * {@link #qualifier()}, and every bean name in {@link #name()} is absent. One matching type or name fails
 * the condition. An empty type list and an empty name list add nothing to the check. The element under
 * test is left out of the lookup. Another bean of the same type or name still counts as present.
 * </p>
 * <p>
 * Type and qualifier matching are the same as {@link ConditionalOnBean}. A subtype counts. A producer is a
 * bean of the type it produces. {@code @Typed} restricts the types, and {@code Object} remains one of them.
 * An empty qualifier list matches by type, including a bean that carries only a custom qualifier. A
 * non-empty list matches a bean that carries every listed qualifier. {@code @Any} may be listed, because
 * every bean has it. {@code @Default} is present when the bean has no qualifier other than {@code @Named}.
 * {@code @Named} is a qualifier of the type match. The string written in {@code @Named} is matched by
 * {@link #name()}.
 * </p>
 * <p>
 * The lookup uses the potential bean set. Declaration order does not change the answer. A bean disabled by
 * its own condition still counts as present, so it still makes this condition fail.
 * </p>
 * <p>
 * CDI Full reads that set once, after every candidate has been collected. CDI Lite records classes and
 * producers while it enhances them, including their qualifiers. A condition that matched, and a bean
 * condition that did not match, are checked again after beans are registered. When the answer is then a
 * non-match, validation reports an error.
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
     * Every type must have no matching bean. The same {@link #qualifier()} list applies to each type. An empty
     * list adds nothing to the check.
     * </p>
     *
     * @return the bean types that must be absent
     */
    Class<?>[] value() default {};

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
    Class<? extends Annotation>[] qualifier() default {};

    /**
     * Bean names that must be absent.
     * <p>
     * A name is the value of {@code @Named}, or the default CDI name when that value is empty. Every listed
     * name must be absent. An empty list adds nothing to the check.
     * </p>
     *
     * @return the bean names that must be absent
     */
    String[] name() default {};
}
