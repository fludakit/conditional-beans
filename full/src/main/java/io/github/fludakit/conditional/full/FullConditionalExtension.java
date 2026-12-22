package io.github.fludakit.conditional.full;

import io.github.fludakit.conditional.Condition;
import io.github.fludakit.conditional.ConditionContext;
import io.github.fludakit.conditional.Conditional;
import io.github.fludakit.conditional.Conditionals;

import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Default;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.Typed;
import jakarta.enterprise.inject.Vetoed;
import jakarta.enterprise.inject.spi.Annotated;
import jakarta.enterprise.inject.spi.AnnotatedField;
import jakarta.enterprise.inject.spi.AnnotatedMethod;
import jakarta.enterprise.inject.spi.AnnotatedType;
import jakarta.enterprise.inject.spi.Extension;
import jakarta.enterprise.inject.spi.ProcessAnnotatedType;
import jakarta.enterprise.inject.spi.ProcessBeanAttributes;
import jakarta.inject.Qualifier;

import java.lang.annotation.Annotation;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public class FullConditionalExtension implements Extension {

    private record BeanCandidate(
            Annotated source,
            Set<Type> types,
            Set<Class<? extends Annotation>> qualifiers,
            String beanName
    ) {
    }

    private final Set<BeanCandidate> discoveredCandidates = ConcurrentHashMap.newKeySet();

    /**
     * Records non-vetoed bean classes and {@code @Produces} methods and fields during
     * {@code ProcessAnnotatedType}, which finishes before {@code ProcessBeanAttributes} begins.
     */
    public <T> void collectCandidates(@Observes ProcessAnnotatedType<T> pat) {
        AnnotatedType<T> annotatedType = pat.getAnnotatedType();
        if (annotatedType.isAnnotationPresent(Vetoed.class)) {
            return;
        }

        // Record the bean class itself
        discoveredCandidates.add(new BeanCandidate(
                annotatedType,
                beanTypes(annotatedType),
                extractQualifiers(annotatedType.getAnnotations()),
                beanName(annotatedType)
        ));

        // Record any @Produces methods declared on this class
        for (AnnotatedMethod<? super T> method : annotatedType.getMethods()) {
            if (method.isAnnotationPresent(Produces.class)) {
                discoveredCandidates.add(new BeanCandidate(
                        method,
                        beanTypes(method),
                        extractQualifiers(method.getAnnotations()),
                        beanName(method)
                ));
            }
        }

        // Record any @Produces fields declared on this class
        for (AnnotatedField<? super T> field : annotatedType.getFields()) {
            if (field.isAnnotationPresent(Produces.class)) {
                discoveredCandidates.add(new BeanCandidate(
                        field,
                        beanTypes(field),
                        extractQualifiers(field.getAnnotations()),
                        beanName(field)
                ));
            }
        }
    }

    /**
     * Evaluates conditions during {@code ProcessBeanAttributes} against the candidates collected earlier.
     * {@code BeanManager.getBeans()} is illegal during bootstrap, so the extension does not call it.
     */
    public <T> void evaluateConditions(@Observes ProcessBeanAttributes<T> pba) {
        Annotated annotated = pba.getAnnotated();
        ConditionContext runtimeContext = createRuntimeContext(annotated);

        for (ConditionalEntry entry : collectConditionalEntries(annotated.getAnnotations())) {
            if (!evaluateConditional(entry.conditional(), entry.targetAnnotation(), runtimeContext)) {
                pba.veto();
                return;
            }
        }
    }

    private record ConditionalEntry(Conditional conditional, Annotation targetAnnotation) {
    }

    private List<ConditionalEntry> collectConditionalEntries(Set<Annotation> annotations) {
        List<ConditionalEntry> result = new ArrayList<>();
        for (Annotation ann : annotations) {
            collectAnnotation(ann, new HashSet<>(), result);
        }
        return result;
    }

    /**
     * Collects conditions declared on {@code ann} and on the annotations it is composed from.
     * The condition is handed the annotation that declares {@code @Conditional}, so a built-in
     * keeps the attributes written on that built-in.
     */
    private void collectAnnotation(Annotation ann, Set<String> visiting, List<ConditionalEntry> result) {
        Class<? extends Annotation> type = ann.annotationType();
        if (type.equals(Conditional.class)) {
            result.add(new ConditionalEntry((Conditional) ann, ann));
            return;
        }
        if (type.equals(Conditionals.class)) {
            for (Conditional conditional : ((Conditionals) ann).value()) {
                result.add(new ConditionalEntry(conditional, conditional));
            }
            return;
        }
        if (type.getName().startsWith("java.lang.") || !visiting.add(type.getName())) {
            return;
        }

        Annotation[] repeated = repeatableElements(ann);
        if (repeated != null) {
            for (Annotation element : repeated) {
                collectAnnotation(element, visiting, result);
            }
            visiting.remove(type.getName());
            return;
        }

        boolean declaredHere = false;
        Conditional conditional = type.getAnnotation(Conditional.class);
        if (conditional != null) {
            result.add(new ConditionalEntry(conditional, ann));
            declaredHere = true;
        }
        Conditionals conditionals = type.getAnnotation(Conditionals.class);
        if (conditionals != null) {
            for (Conditional nested : conditionals.value()) {
                result.add(new ConditionalEntry(nested, ann));
            }
            declaredHere = true;
        }
        if (!declaredHere) {
            for (Annotation meta : type.getAnnotations()) {
                collectAnnotation(meta, visiting, result);
            }
        }
        visiting.remove(type.getName());
    }

    private Annotation[] repeatableElements(Annotation ann) {
        Class<? extends Annotation> type = ann.annotationType();
        if (type.getAnnotation(java.lang.annotation.Repeatable.class) == null) {
            return null;
        }
        try {
            Object value = type.getMethod("value").invoke(ann);
            if (value instanceof Annotation[] elements) {
                return elements;
            }
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed unwrapping repeatable annotation: " + type.getName(), e);
        }
        return null;
    }

    private Set<Class<? extends Annotation>> extractQualifiers(Set<Annotation> annotations) {
        Set<Class<? extends Annotation>> qualifiers = annotations.stream()
                .map(Annotation::annotationType)
                .filter(type -> type.isAnnotationPresent(Qualifier.class))
                .collect(Collectors.toSet());

        boolean hasCustomQualifier = qualifiers.stream()
                .anyMatch(q -> !q.equals(Any.class) && !q.equals(jakarta.inject.Named.class));

        if (!hasCustomQualifier) {
            qualifiers.add(Default.class);
        }
        qualifiers.add(Any.class);
        return qualifiers;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private boolean evaluateConditional(Conditional conditional, Annotation targetAnnotation, ConditionContext context) {
        for (Class<? extends Condition> condClass : conditional.value()) {
            try {
                Condition condition = condClass.getDeclaredConstructor().newInstance();
                if (!condition.matches(context, targetAnnotation)) {
                    return false;
                }
            } catch (Exception e) {
                if (e instanceof RuntimeException re) {
                    throw re;
                }
                throw new jakarta.enterprise.inject.spi.DefinitionException(
                        "Condition evaluation failed for " + condClass.getName(), e);
            }
        }
        return true;
    }

    private ConditionContext createRuntimeContext(Annotated currentTarget) {
        return new ConditionContext() {
            @Override
            public Optional<String> getProperty(String key) {
                String val = System.getProperty(key);
                if (val == null) {
                    val = System.getenv(key);
                    if (val == null && key != null && key.contains(".")) {
                        val = System.getenv(key.replace('.', '_').toUpperCase());
                    }
                }
                return Optional.ofNullable(val);
            }

            @Override
            public boolean hasClass(String... classNames) {
                ClassLoader loader = Thread.currentThread().getContextClassLoader();
                for (String className : classNames) {
                    try {
                        Class.forName(className, false, loader);
                    } catch (ClassNotFoundException e) {
                        return false;
                    }
                }
                return true;
            }

            @Override
            @SafeVarargs
            public final boolean hasBean(Class<?> beanType, Class<? extends Annotation>... qualifiers) {
                return discoveredCandidates.stream()
                        .filter(candidate -> !candidate.source().equals(currentTarget))
                        .anyMatch(candidate -> {
                            if (!matchesType(candidate.types(), beanType)) {
                                return false;
                            }
                            if (qualifiers.length == 0) {
                                return true;
                            }
                            Set<Class<? extends Annotation>> required = new HashSet<>(Arrays.asList(qualifiers));
                            required.remove(Any.class);
                            return candidate.qualifiers().containsAll(required);
                        });
            }

            @Override
            public boolean hasBean(String beanName) {
                if (beanName == null || beanName.isEmpty()) {
                    return false;
                }
                return discoveredCandidates.stream()
                        .filter(candidate -> !candidate.source().equals(currentTarget))
                        .anyMatch(candidate -> beanName.equals(candidate.beanName()));
            }
        };
    }

    /**
     * The CDI bean name. A bean is named when it or one of its stereotypes declares {@code @Named}.
     * An empty {@code @Named} value uses the default name.
     */
    private String beanName(Annotated annotated) {
        jakarta.inject.Named named = annotated.getAnnotation(jakarta.inject.Named.class);
        boolean namedByStereotype = false;
        if (named == null) {
            for (Annotation annotation : annotated.getAnnotations()) {
                Class<? extends Annotation> type = annotation.annotationType();
                if (type.isAnnotationPresent(jakarta.enterprise.inject.Stereotype.class)
                        && type.isAnnotationPresent(jakarta.inject.Named.class)) {
                    namedByStereotype = true;
                    break;
                }
            }
        }
        if (named == null && !namedByStereotype) {
            return null;
        }
        if (named != null && !named.value().isEmpty()) {
            return named.value();
        }
        return defaultBeanName(annotated);
    }

    private String defaultBeanName(Annotated annotated) {
        if (annotated instanceof AnnotatedMethod<?> method) {
            return method.getJavaMember().getName();
        }
        if (annotated instanceof AnnotatedField<?> field) {
            return field.getJavaMember().getName();
        }
        if (annotated instanceof AnnotatedType<?> type) {
            return decapitalize(type.getJavaClass().getSimpleName());
        }
        return null;
    }

    private static String decapitalize(String name) {
        if (name == null || name.isEmpty()) {
            return name;
        }
        if (name.length() > 1 && Character.isUpperCase(name.charAt(0)) && Character.isUpperCase(name.charAt(1))) {
            return name;
        }
        char[] chars = name.toCharArray();
        chars[0] = Character.toLowerCase(chars[0]);
        return new String(chars);
    }

    private Set<Type> beanTypes(Annotated annotated) {
        Typed typed = annotated.getAnnotation(Typed.class);
        if (typed != null) {
            Set<Type> types = new HashSet<>(Arrays.asList(typed.value()));
            types.add(Object.class);
            return types;
        }
        return new HashSet<>(annotated.getTypeClosure());
    }

    private boolean matchesType(Set<Type> candidateTypes, Class<?> targetType) {
        for (Type type : candidateTypes) {
            if (type instanceof Class<?> clazz && targetType.isAssignableFrom(clazz)) {
                return true;
            }
            if (type instanceof java.lang.reflect.ParameterizedType pt
                    && pt.getRawType() instanceof Class<?> rawClazz
                    && targetType.isAssignableFrom(rawClazz)) {
                return true;
            }
        }
        return false;
    }
}
