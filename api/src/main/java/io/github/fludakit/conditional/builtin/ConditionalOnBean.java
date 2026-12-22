package io.github.fludakit.conditional.builtin;

import io.github.fludakit.conditional.Conditional;

import java.lang.annotation.Annotation;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Activates the annotated element when a bean of every named type is part of the deployment.
 * <p>
 * The condition matches when every type in {@link #value()} has a bean that satisfies {@link #qualifier()},
 * and every bean name in {@link #name()} is present. An empty type list and an empty name list add nothing
 * to the check. The element under test is left out of the lookup. Another bean of the same type or name
 * still matches. A type and a name do not have to belong to the same bean.
 * </p>
 * <p>
 * A bean satisfies a type when one of its bean types is that type or a subtype. A producer is a bean of the
 * type it produces. {@code @Typed} restricts those types, and {@code Object} remains one of them.
 * </p>
 * <p>
 * Qualifiers are matched as follows. The same list applies to every type:
 * </p>
 * <ul>
 * <li>An empty list matches by type. A bean that carries only a custom qualifier still matches.</li>
 * <li>A non-empty list matches a bean that carries every listed qualifier.</li>
 * <li>{@code @Any} may be listed. Every bean has it.</li>
 * <li>{@code @Default} is present when the bean has no qualifier other than {@code @Named}.</li>
 * <li>{@code @Named} is a qualifier of the type match. A bean declared {@code @Named} also has
 * {@code @Default} when it has no other qualifier. The string written in {@code @Named} is matched by
 * {@link #name()}, not by this qualifier list.</li>
 * </ul>
 * <p>
 * The lookup uses the potential bean set: the beans that could be part of the deployment. Declaration order
 * does not change the answer. A bean disabled by its own condition still counts as present.
 * </p>
 * <p>
 * CDI Full reads that set once, after every candidate has been collected. CDI Lite records classes and
 * producers while it enhances them, including their qualifiers. A bean condition that does not match during
 * that pass is checked again after beans are registered. When it still does not match, validation reports an
 * error.
 * </p>
 * <p>
 * Together with every other {@link io.github.fludakit.conditional.Conditional} on the element, this condition
 * has to match.
 * </p>
 *
 * <pre>{@code
 * @ApplicationScoped
 * @ConditionalOnBean(PaymentService.class)
 * public class ChinaPaymentService implements PaymentService {
 * }
 * }</pre>
 *
 * @see ConditionalOnMissingBean
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.FIELD, ElementType.ANNOTATION_TYPE })
@Conditional(OnBeanCondition.class)

public @interface ConditionalOnBean {

    /**
     * Bean types that must be present.
     * <p>
     * Every type must have a matching bean. The same {@link #qualifier()} list applies to each type. An empty
     * list adds nothing to the check.
     * </p>
     *
     * @return the bean types that must be present
     */
    Class<?>[] value() default {};

    /**
     * Qualifier types the matching bean must carry.
     * <p>
     * An empty list matches by type. Otherwise every listed qualifier must be present. {@code @Any},
     * {@code @Default}, and {@code @Named} follow the rules on this annotation.
     * </p>
     *
     * @return the required qualifier types
     */
    Class<? extends Annotation>[] qualifier() default {};

    /**
     * Bean names that must be present.
     * <p>
     * A name is the value of {@code @Named}. When {@code @Named} has an empty value, the name is the default
     * CDI name: the decapitalized simple class name, the producer method name, or the producer field name.
     * A bean without {@code @Named} has no name. Every listed name must be present. An empty list adds
     * nothing to the check.
     * </p>
     *
     * @return the bean names that must be present
     */
    String[] name() default {};
}
