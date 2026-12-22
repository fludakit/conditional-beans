package io.github.fludakit.conditional.lite;

import io.github.fludakit.conditional.Condition;
import io.github.fludakit.conditional.ConditionContext;
import io.github.fludakit.conditional.Conditional;
import io.github.fludakit.conditional.Conditionals;
import io.github.fludakit.conditional.Fallback;
import io.github.fludakit.conditional.internal.Regular;

import jakarta.annotation.Priority;
import jakarta.enterprise.context.NormalScope;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.Stereotype;
import jakarta.enterprise.inject.Vetoed;
import jakarta.enterprise.inject.build.compatible.spi.BeanInfo;
import jakarta.enterprise.inject.build.compatible.spi.BuildCompatibleExtension;
import jakarta.enterprise.inject.build.compatible.spi.ClassConfig;
import jakarta.enterprise.inject.build.compatible.spi.Discovery;
import jakarta.enterprise.inject.build.compatible.spi.Enhancement;
import jakarta.enterprise.inject.build.compatible.spi.FieldConfig;
import jakarta.enterprise.inject.build.compatible.spi.Messages;
import jakarta.enterprise.inject.build.compatible.spi.MethodConfig;
import jakarta.enterprise.inject.build.compatible.spi.Registration;
import jakarta.enterprise.inject.build.compatible.spi.ScannedClasses;
import jakarta.enterprise.inject.build.compatible.spi.Types;
import jakarta.enterprise.inject.build.compatible.spi.Validation;
import jakarta.enterprise.lang.model.AnnotationInfo;
import jakarta.enterprise.lang.model.AnnotationMember;
import jakarta.enterprise.lang.model.AnnotationTarget;
import jakarta.enterprise.lang.model.declarations.ClassInfo;
import jakarta.enterprise.lang.model.declarations.FieldInfo;
import jakarta.enterprise.lang.model.declarations.MethodInfo;
import jakarta.enterprise.lang.model.types.Type;
import jakarta.inject.Qualifier;
import jakarta.inject.Scope;

import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class LiteConditionalExtension implements BuildCompatibleExtension {

    private final Set<String> discoveredClasses = ConcurrentHashMap.newKeySet();
    private final Set<String> rejectedClasses = ConcurrentHashMap.newKeySet();
    private final Set<BeanInfo> registeredBeans = ConcurrentHashMap.newKeySet();
    private final Set<AnnotationTarget> deferredConditionalTargets = ConcurrentHashMap.newKeySet();
    private final Fallbacks fallbacks = new Fallbacks();

    @Discovery
    public void discoverRegularQualifier(ScannedClasses classes) {
        classes.add(Regular.class.getName());
    }

    @Enhancement(types = Object.class, withSubtypes = true)
    public void enhanceClass(ClassConfig classConfig) {
        ClassInfo classInfo = classConfig.info();
        discoveredClasses.add(classInfo.name());

        List<AnnotationInfo> conditionalAnns = unwrapConditionalAnnotations(classInfo.annotations());
        if (conditionalAnns.isEmpty()) {
            return;
        }

        ConditionContext context = createBuildContext(classInfo);
        if (unmatchedAnnotation(conditionalAnns, context) != null) {
            rejectClass(classInfo.name());
            if (classInfo.hasAnnotation(Fallback.class)) {
                Fallbacks.disable(classConfig);
            } else {
                classConfig.removeAllAnnotations().addAnnotation(Vetoed.class);
            }
            return;
        }

        deferredConditionalTargets.add(classInfo);
    }

    @Enhancement(types = Object.class, withSubtypes = true)
    public void enhanceProducerMethod(MethodConfig methodConfig) {
        MethodInfo methodInfo = methodConfig.info();
        if (!methodInfo.hasAnnotation(Produces.class)) {
            return;
        }

        recordDeclaringClass(methodInfo.declaringClass().name());

        List<AnnotationInfo> conditionalAnns = unwrapConditionalAnnotations(methodInfo.annotations());
        if (conditionalAnns.isEmpty()) {
            return;
        }

        ConditionContext context = createBuildContext(methodInfo);
        if (unmatchedAnnotation(conditionalAnns, context) != null) {
            methodConfig.removeAnnotation(a -> a.declaration().name().equals(Produces.class.getName()));
            return;
        }

        deferredConditionalTargets.add(methodInfo);
    }

    @Enhancement(types = Object.class, withSubtypes = true)
    public void enhanceProducerField(FieldConfig fieldConfig) {
        FieldInfo fieldInfo = fieldConfig.info();
        if (!fieldInfo.hasAnnotation(Produces.class)) {
            return;
        }

        recordDeclaringClass(fieldInfo.declaringClass().name());

        List<AnnotationInfo> conditionalAnns = unwrapConditionalAnnotations(fieldInfo.annotations());
        if (conditionalAnns.isEmpty()) {
            return;
        }

        ConditionContext context = createBuildContext(fieldInfo);
        if (unmatchedAnnotation(conditionalAnns, context) != null) {
            fieldConfig.removeAnnotation(a -> a.declaration().name().equals(Produces.class.getName()));
            return;
        }

        deferredConditionalTargets.add(fieldInfo);
    }

    // Conditions run at the default priority (2500). Index surviving candidates
    // before qualifying beans and single-valued injection points.
    @Priority(2600)
    @Enhancement(types = Object.class, withSubtypes = true,
            withAnnotations = { NormalScope.class, Scope.class, Stereotype.class, Produces.class })
    public void indexCandidates(ClassInfo type, Types types) {
        fallbacks.index(type, types);
    }

    @Priority(2700)
    @Enhancement(types = Object.class, withSubtypes = true)
    public void resolveFallbacks(ClassConfig config) {
        fallbacks.configure(config);
    }

    @Registration(types = Object.class)
    public void collectRegisteredBeans(BeanInfo beanInfo) {
        registeredBeans.add(beanInfo);
    }

    @Validation
    public void validateDeferredConditions(Messages messages) {
        for (AnnotationTarget target : deferredConditionalTargets) {
            List<AnnotationInfo> anns = unwrapConditionalAnnotations(target.annotations());
            if (anns.isEmpty()) {
                continue;
            }
            ConditionContext context = createBuildContext(target);
            AnnotationInfo failed = unmatchedAnnotation(anns, context);
            if (failed != null) {
                messages.error(describe(target) + " failed condition " + failed.declaration().name()
                        + " after full bean registration.");
            }
        }
    }

    /**
     * Records a class seen from a producer. Class enhancement may already have rejected it, and this must not
     * put that class back. The container does not promise that class enhancement runs first, so a class that
     * has not been rejected yet is recorded here.
     */
    private void recordDeclaringClass(String className) {
        synchronized (discoveredClasses) {
            if (!rejectedClasses.contains(className)) {
                discoveredClasses.add(className);
            }
        }
    }

    private void rejectClass(String className) {
        synchronized (discoveredClasses) {
            discoveredClasses.remove(className);
            rejectedClasses.add(className);
        }
    }

    private String describe(AnnotationTarget target) {
        if (target.isDeclaration()) {
            if (target.asDeclaration().isClass()) {
                return "Bean class " + target.asDeclaration().asClass().name();
            }
            if (target.asDeclaration().isMethod()) {
                MethodInfo m = target.asDeclaration().asMethod();
                return "Producer method " + m.declaringClass().name() + "#" + m.name();
            }
            if (target.asDeclaration().isField()) {
                FieldInfo f = target.asDeclaration().asField();
                return "Producer field " + f.declaringClass().name() + "#" + f.name();
            }
        }
        return "Conditional element";
    }

    private List<AnnotationInfo> unwrapConditionalAnnotations(Collection<AnnotationInfo> annotations) {
        List<AnnotationInfo> result = new ArrayList<>();

        if (annotations == null) {
            return result;
        }

        for (AnnotationInfo annInfo : annotations) {
            try {
                ClassInfo decl = annInfo.declaration();
                if (decl == null) {
                    continue;
                }
                String name = decl.name();

                // Direct @Conditional / @Conditionals on the element
                if (Conditional.class.getName().equals(name) || Conditionals.class.getName().equals(name)) {
                    result.add(annInfo);
                    continue;
                }

                // Meta-annotation/stereotype carrying @Conditional or @Conditionals
                if (decl.hasAnnotation(Conditional.class) || decl.hasAnnotation(Conditionals.class)) {
                    result.add(annInfo);
                    continue;
                }

                // Repeatable container whose elements carry conditional annotations
                try {
                    AnnotationMember valueMember = annInfo.member("value");
                    if (valueMember != null) {
                        collectNestedConditionalAnnotations(valueMember, result);
                    }
                } catch (Throwable ignored) {
                    // Defensive: some BCE/ArC implementations may behave differently
                }
            } catch (Throwable ignored) {
                // Skip problematic annotations defensively
            }
        }
        return result;
    }

    private void collectNestedConditionalAnnotations(AnnotationMember member, List<AnnotationInfo> result) {
        AnnotationMember.Kind kind;
        try {
            kind = member.kind();
        } catch (Exception e) {
            return;
        }

        if (kind == AnnotationMember.Kind.ARRAY) {
            List<AnnotationMember> elements;
            try {
                elements = member.asArray();
            } catch (Exception e) {
                return;
            }
            for (AnnotationMember element : elements) {
                collectNestedConditionalAnnotations(element, result);
            }
            return;
        }

        if (kind == AnnotationMember.Kind.NESTED_ANNOTATION) {
            AnnotationInfo nested;
            try {
                nested = member.asNestedAnnotation();
            } catch (Exception e) {
                return;
            }
            ClassInfo nestedDecl = nested.declaration();
            String nestedName = nestedDecl.name();
            if (Conditional.class.getName().equals(nestedName)
                    || Conditionals.class.getName().equals(nestedName)
                    || nestedDecl.hasAnnotation(Conditional.class)
                    || nestedDecl.hasAnnotation(Conditionals.class)) {
                result.add(nested);
            }
        }
    }

    /**
     * @return the first conditional annotation that does not match, or {@code null} when every one matches
     */
    private AnnotationInfo unmatchedAnnotation(List<AnnotationInfo> conditionalAnns, ConditionContext context) {
        for (AnnotationInfo customAnn : conditionalAnns) {
            String name = customAnn.declaration().name();

            if (Conditional.class.getName().equals(name)) {
                if (!evaluateConditionalMeta(customAnn, customAnn, context)) {
                    return customAnn;
                }
                continue;
            }

            if (Conditionals.class.getName().equals(name)) {
                AnnotationMember value = customAnn.member("value");
                if (value != null) {
                    for (AnnotationMember element : safeArray(value)) {
                        if (isNested(element)) {
                            AnnotationInfo meta = element.asNestedAnnotation();
                            if (!evaluateConditionalMeta(meta, customAnn, context)) {
                                return customAnn;
                            }
                        }
                    }
                }
                continue;
            }

            ClassInfo customDecl = customAnn.declaration();

            if (customDecl.hasAnnotation(Conditional.class)) {
                AnnotationInfo meta = customDecl.annotation(Conditional.class);
                if (meta != null && !evaluateConditionalMeta(meta, customAnn, context)) {
                    return customAnn;
                }
            }

            if (customDecl.hasAnnotation(Conditionals.class)) {
                AnnotationInfo metaContainer = customDecl.annotation(Conditionals.class);
                if (metaContainer != null) {
                    AnnotationMember value = metaContainer.member("value");
                    if (value != null) {
                        for (AnnotationMember element : safeArray(value)) {
                            if (isNested(element)) {
                                AnnotationInfo meta = element.asNestedAnnotation();
                                if (!evaluateConditionalMeta(meta, customAnn, context)) {
                                    return customAnn;
                                }
                            }
                        }
                    }
                }
            }
        }
        return null;
    }

    private boolean isNested(AnnotationMember member) {
        try {
            return member.kind() == AnnotationMember.Kind.NESTED_ANNOTATION;
        } catch (Exception e) {
            return false;
        }
    }

    private List<AnnotationMember> safeArray(AnnotationMember member) {
        try {
            if (member.kind() == AnnotationMember.Kind.ARRAY) {
                return member.asArray();
            }
        } catch (Exception ignored) {
        }
        return List.of();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private boolean evaluateConditionalMeta(
            AnnotationInfo conditionalMeta,
            AnnotationInfo targetAnnotation,
            ConditionContext context) {

        Annotation proxy = AnnotationProxyFactory.create(targetAnnotation);
        AnnotationMember valueMember = conditionalMeta.member("value");
        if (valueMember == null) {
            return true;
        }

        for (AnnotationMember conditionMember : safeArray(valueMember)) {
            String conditionClassName = "<unknown>";
            try {
                conditionClassName = conditionMember.asType().asClass().declaration().name();
                Class<?> clazz = Class.forName(conditionClassName, false, Thread.currentThread().getContextClassLoader());
                Condition condition = (Condition) clazz.getDeclaredConstructor().newInstance();
                if (!condition.matches(context, proxy)) {
                    return false;
                }
            } catch (Exception e) {
                throw new RuntimeException("Build-time condition evaluation failed for " + conditionClassName, e);
            }
        }
        return true;
    }

    private ConditionContext createBuildContext(Object currentTarget) {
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
                String targetTypeName = beanType.getName();

                if (!registeredBeans.isEmpty()) {
                    return registeredBeans.stream()
                            .filter(bean -> !isSameTarget(bean, currentTarget))
                            .anyMatch(bean ->
                                    bean.types().stream().anyMatch(t -> matchesType(t, targetTypeName))
                                            && matchesQualifiers(bean.qualifiers(), qualifiers)
                            );
                }

                if (qualifiers.length > 0) {
                    return false;
                }
                return discoveredClasses.stream()
                        .filter(name -> !(currentTarget instanceof ClassInfo ci && ci.name().equals(name)))
                        .anyMatch(name -> targetTypeName.equals(name) || isKnownAssignable(name, targetTypeName));
            }
        };
    }

    private boolean isKnownAssignable(String candidateName, String targetTypeName) {
        try {
            Class<?> candidate = Class.forName(candidateName, false, Thread.currentThread().getContextClassLoader());
            Class<?> target = Class.forName(targetTypeName, false, Thread.currentThread().getContextClassLoader());
            return target.isAssignableFrom(candidate);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean isSameTarget(BeanInfo bean, Object currentTarget) {
        if (currentTarget instanceof ClassInfo classInfo && bean.declaringClass() != null) {
            return bean.declaringClass().name().equals(classInfo.name()) && !bean.isProducerMethod() && !bean.isProducerField();
        }
        if (currentTarget instanceof MethodInfo methodInfo && bean.isProducerMethod()) {
            return bean.declaringClass() != null
                    && bean.declaringClass().name().equals(methodInfo.declaringClass().name())
                    && bean.name() != null
                    && bean.name().equals(methodInfo.name());
        }
        if (currentTarget instanceof FieldInfo fieldInfo && bean.isProducerField()) {
            return bean.declaringClass() != null
                    && bean.declaringClass().name().equals(fieldInfo.declaringClass().name())
                    && bean.name() != null
                    && bean.name().equals(fieldInfo.name());
        }
        return false;
    }

    private boolean matchesType(Type type, String targetTypeName) {
        if (!type.isClass()) {
            return false;
        }
        return isSubtypeOf(type.asClass().declaration(), targetTypeName);
    }

    private boolean isSubtypeOf(ClassInfo classInfo, String targetTypeName) {
        if (classInfo == null) {
            return false;
        }
        if (classInfo.name().equals(targetTypeName)) {
            return true;
        }
        Type superClass = classInfo.superClass();
        if (superClass != null && superClass.isClass()
                && isSubtypeOf(superClass.asClass().declaration(), targetTypeName)) {
            return true;
        }
        for (Type superInterface : classInfo.superInterfaces()) {
            if (superInterface.isClass()
                    && isSubtypeOf(superInterface.asClass().declaration(), targetTypeName)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesQualifiers(
            Collection<AnnotationInfo> presentAnnotations,
            Class<? extends Annotation>[] requiredQualifiers) {

        if (requiredQualifiers.length == 0) {
            return true;
        }

        List<AnnotationInfo> typeSafeQualifiers = presentAnnotations.stream()
                .filter(ann -> ann.declaration() != null && ann.declaration().hasAnnotation(Qualifier.class))
                .filter(ann -> !ann.name().equals(jakarta.inject.Named.class.getName()))
                .toList();

        for (Class<? extends Annotation> required : requiredQualifiers) {
            if (required.equals(Any.class)) {
                continue;
            }
            boolean matched = typeSafeQualifiers.stream()
                    .anyMatch(present -> present.name().equals(required.getName()));
            if (!matched) {
                return false;
            }
        }
        return true;
    }
}
