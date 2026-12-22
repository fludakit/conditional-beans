package io.github.fludakit.conditional.lite;

import io.github.fludakit.conditional.Condition;
import io.github.fludakit.conditional.ConditionContext;
import io.github.fludakit.conditional.Conditional;
import io.github.fludakit.conditional.Conditionals;

import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.Vetoed;
import jakarta.enterprise.inject.build.compatible.spi.BeanInfo;
import jakarta.enterprise.inject.build.compatible.spi.BuildCompatibleExtension;
import jakarta.enterprise.inject.build.compatible.spi.ClassConfig;
import jakarta.enterprise.inject.build.compatible.spi.Enhancement;
import jakarta.enterprise.inject.build.compatible.spi.FieldConfig;
import jakarta.enterprise.inject.build.compatible.spi.Messages;
import jakarta.enterprise.inject.build.compatible.spi.MethodConfig;
import jakarta.enterprise.inject.build.compatible.spi.Registration;
import jakarta.enterprise.inject.build.compatible.spi.Validation;
import jakarta.enterprise.lang.model.AnnotationInfo;
import jakarta.enterprise.lang.model.AnnotationMember;
import jakarta.enterprise.lang.model.AnnotationTarget;
import jakarta.enterprise.lang.model.declarations.ClassInfo;
import jakarta.enterprise.lang.model.declarations.FieldInfo;
import jakarta.enterprise.lang.model.declarations.MethodInfo;
import jakarta.enterprise.lang.model.types.Type;
import jakarta.inject.Qualifier;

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
    private final Set<Candidate> discoveredCandidates = ConcurrentHashMap.newKeySet();
    private final Set<BeanInfo> registeredBeans = ConcurrentHashMap.newKeySet();
    private final Set<AnnotationTarget> deferredConditionalTargets = ConcurrentHashMap.newKeySet();
    private final ThreadLocal<Boolean> beanLookup = ThreadLocal.withInitial(() -> false);

    private record Candidate(
            String id,
            Set<String> types,
            Set<String> qualifiers,
            String beanName,
            String declaringClass,
            String memberName,
            boolean producer) {
    }

    @Enhancement(types = Object.class, withSubtypes = true)
    public void enhanceClass(ClassConfig classConfig) {
        ClassInfo classInfo = classConfig.info();
        discoveredClasses.add(classInfo.name());
        recordClassCandidate(classInfo);

        List<AnnotationInfo> conditionalAnns = unwrapConditionalAnnotations(classInfo.annotations());
        if (conditionalAnns.isEmpty()) {
            return;
        }

        ConditionContext context = createBuildContext(classInfo);
        if (unmatchedAnnotation(conditionalAnns, context) != null) {
            if (deferBeanFailure()) {
                deferredConditionalTargets.add(classInfo);
                return;
            }
            rejectClass(classInfo.name());
            classConfig.removeAllAnnotations();
            classConfig.addAnnotation(Vetoed.class);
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
        recordProducerCandidate(methodInfo.declaringClass().name(), methodInfo.name(), methodInfo.returnType(),
                methodInfo.annotations());

        List<AnnotationInfo> conditionalAnns = unwrapConditionalAnnotations(methodInfo.annotations());
        if (conditionalAnns.isEmpty()) {
            return;
        }

        ConditionContext context = createBuildContext(methodInfo);
        if (unmatchedAnnotation(conditionalAnns, context) != null) {
            if (deferBeanFailure()) {
                deferredConditionalTargets.add(methodInfo);
                return;
            }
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
        recordProducerCandidate(fieldInfo.declaringClass().name(), fieldInfo.name(), fieldInfo.type(),
                fieldInfo.annotations());

        List<AnnotationInfo> conditionalAnns = unwrapConditionalAnnotations(fieldInfo.annotations());
        if (conditionalAnns.isEmpty()) {
            return;
        }

        ConditionContext context = createBuildContext(fieldInfo);
        if (unmatchedAnnotation(conditionalAnns, context) != null) {
            if (deferBeanFailure()) {
                deferredConditionalTargets.add(fieldInfo);
                return;
            }
            fieldConfig.removeAnnotation(a -> a.declaration().name().equals(Produces.class.getName()));
            return;
        }

        deferredConditionalTargets.add(fieldInfo);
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
            collectAnnotation(annInfo, new java.util.HashSet<>(), result);
        }
        return result;
    }

    /**
     * Collects the annotations that declare a condition, including a built-in written on an application
     * annotation. The collected annotation is the one that declares {@code @Conditional}.
     */
    private void collectAnnotation(AnnotationInfo ann, Set<String> visiting, List<AnnotationInfo> result) {
        ClassInfo decl = ann.declaration();
        if (decl == null) {
            return;
        }
        String name = decl.name();
        if (Conditional.class.getName().equals(name) || Conditionals.class.getName().equals(name)) {
            result.add(ann);
            return;
        }
        if (name.startsWith("java.lang.") || !visiting.add(name)) {
            return;
        }

        List<AnnotationInfo> repeated = repeatableElements(ann, decl);
        if (repeated != null) {
            for (AnnotationInfo element : repeated) {
                collectAnnotation(element, visiting, result);
            }
            visiting.remove(name);
            return;
        }

        if (decl.hasAnnotation(Conditional.class) || decl.hasAnnotation(Conditionals.class)) {
            result.add(ann);
        } else {
            for (AnnotationInfo meta : decl.annotations()) {
                collectAnnotation(meta, visiting, result);
            }
        }
        visiting.remove(name);
    }

    private List<AnnotationInfo> repeatableElements(AnnotationInfo ann, ClassInfo decl) {
        if (!decl.hasAnnotation(java.lang.annotation.Repeatable.class)) {
            return null;
        }
        AnnotationMember value = ann.member("value");
        if (value == null) {
            return null;
        }
        List<AnnotationInfo> elements = new ArrayList<>();
        for (AnnotationMember element : safeArray(value)) {
            if (isNested(element)) {
                elements.add(element.asNestedAnnotation());
            }
        }
        return elements;
    }

    /**
     * @return the first conditional annotation that does not match, or {@code null} when every one matches
     */
    private AnnotationInfo unmatchedAnnotation(List<AnnotationInfo> conditionalAnns, ConditionContext context) {
        beanLookup.set(false);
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
                            if (!evaluateConditionalMeta(meta, meta, context)) {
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
                if (e instanceof RuntimeException re) {
                    throw re;
                }
                throw new jakarta.enterprise.inject.spi.DeploymentException(
                        "Condition evaluation failed for " + conditionClassName, e);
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
                beanLookup.set(true);
                String targetTypeName = beanType.getName();

                if (!registeredBeans.isEmpty()) {
                    return registeredBeans.stream()
                            .filter(bean -> !isSameTarget(bean, currentTarget))
                            .anyMatch(bean ->
                                    bean.types().stream().anyMatch(t -> matchesType(t, targetTypeName))
                                            && matchesQualifiers(bean.qualifiers(), qualifiers)
                            );
                }

                return discoveredCandidates.stream()
                        .filter(candidate -> !isSameCandidate(candidate, currentTarget))
                        .anyMatch(candidate -> candidate.types().stream().anyMatch(type ->
                                targetTypeName.equals(type) || isKnownAssignable(type, targetTypeName))
                                && matchesQualifierNames(candidate.qualifiers(), qualifiers));
            }

            @Override
            public boolean hasBean(String beanName) {
                beanLookup.set(true);
                if (beanName == null || beanName.isEmpty()) {
                    return false;
                }
                if (!registeredBeans.isEmpty()) {
                    return registeredBeans.stream()
                            .filter(bean -> !isSameTarget(bean, currentTarget))
                            .anyMatch(bean -> beanName.equals(bean.name()));
                }
                return discoveredCandidates.stream()
                        .filter(candidate -> !isSameCandidate(candidate, currentTarget))
                        .anyMatch(candidate -> beanName.equals(candidate.beanName()));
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

        Set<String> present = qualifierNames(presentAnnotations);
        return matchesQualifierNames(present, requiredQualifiers);
    }

    private boolean matchesQualifierNames(Set<String> present, Class<? extends Annotation>[] requiredQualifiers) {
        if (requiredQualifiers.length == 0) {
            return true;
        }
        for (Class<? extends Annotation> required : requiredQualifiers) {
            if (required.equals(Any.class)) {
                continue;
            }
            if (!present.contains(required.getName())) {
                return false;
            }
        }
        return true;
    }

    private Set<String> qualifierNames(Collection<AnnotationInfo> annotations) {
        Set<String> qualifiers = ConcurrentHashMap.newKeySet();
        boolean custom = false;
        for (AnnotationInfo ann : annotations) {
            if (ann.declaration() == null || !ann.declaration().hasAnnotation(Qualifier.class)) {
                continue;
            }
            String name = ann.declaration().name();
            qualifiers.add(name);
            if (!name.equals(Any.class.getName()) && !name.equals(jakarta.inject.Named.class.getName())) {
                custom = true;
            }
        }
        if (!custom) {
            qualifiers.add(jakarta.enterprise.inject.Default.class.getName());
        }
        qualifiers.add(Any.class.getName());
        return qualifiers;
    }

    private void recordClassCandidate(ClassInfo classInfo) {
        Set<String> types = ConcurrentHashMap.newKeySet();
        AnnotationInfo typed = classInfo.annotation(jakarta.enterprise.inject.Typed.class);
        if (typed != null && typed.member("value") != null) {
            for (AnnotationMember member : safeArray(typed.member("value"))) {
                if (member.kind() == AnnotationMember.Kind.CLASS) {
                    types.add(member.asType().asClass().declaration().name());
                }
            }
            types.add(Object.class.getName());
        } else {
            collectTypeNames(classInfo, types);
        }
        discoveredCandidates.add(new Candidate(
                classInfo.name(),
                types,
                qualifierNames(classInfo.annotations()),
                beanName(classInfo.annotations(), decapitalize(classInfo.simpleName())),
                classInfo.name(),
                null,
                false));
    }

    private void recordProducerCandidate(
            String declaringClass,
            String memberName,
            Type producedType,
            Collection<AnnotationInfo> annotations) {
        if (producedType == null || !producedType.isClass()) {
            return;
        }
        Set<String> types = ConcurrentHashMap.newKeySet();
        collectTypeNames(producedType.asClass().declaration(), types);
        discoveredCandidates.add(new Candidate(
                declaringClass + "#" + memberName,
                types,
                qualifierNames(annotations),
                beanName(annotations, memberName),
                declaringClass,
                memberName,
                true));
    }

    private void collectTypeNames(ClassInfo classInfo, Set<String> types) {
        if (classInfo == null || !types.add(classInfo.name())) {
            return;
        }
        if (classInfo.superClassDeclaration() != null) {
            collectTypeNames(classInfo.superClassDeclaration(), types);
        }
        for (ClassInfo superInterface : classInfo.superInterfacesDeclarations()) {
            collectTypeNames(superInterface, types);
        }
    }

    private boolean isSameCandidate(Candidate candidate, Object currentTarget) {
        if (currentTarget instanceof ClassInfo classInfo) {
            return !candidate.producer() && classInfo.name().equals(candidate.declaringClass());
        }
        if (currentTarget instanceof MethodInfo methodInfo) {
            return candidate.producer()
                    && methodInfo.declaringClass().name().equals(candidate.declaringClass())
                    && methodInfo.name().equals(candidate.memberName());
        }
        if (currentTarget instanceof FieldInfo fieldInfo) {
            return candidate.producer()
                    && fieldInfo.declaringClass().name().equals(candidate.declaringClass())
                    && fieldInfo.name().equals(candidate.memberName());
        }
        return false;
    }

    /**
     * A bean lookup during enhancement can fail only because the other bean has not been seen yet.
     * That failure is checked again after registration.
     */
    private boolean deferBeanFailure() {
        return registeredBeans.isEmpty() && Boolean.TRUE.equals(beanLookup.get());
    }

    /**
     * The CDI bean name. A bean is named when it or one of its stereotypes declares {@code @Named}.
     * An empty {@code @Named} value uses {@code defaultName}.
     */
    private String beanName(Collection<AnnotationInfo> annotations, String defaultName) {
        AnnotationInfo named = null;
        boolean namedByStereotype = false;
        for (AnnotationInfo ann : annotations) {
            if (ann.declaration() == null) {
                continue;
            }
            if (jakarta.inject.Named.class.getName().equals(ann.declaration().name())) {
                named = ann;
            } else if (ann.declaration().hasAnnotation(jakarta.enterprise.inject.Stereotype.class)
                    && ann.declaration().hasAnnotation(jakarta.inject.Named.class)) {
                namedByStereotype = true;
            }
        }
        if (named == null && !namedByStereotype) {
            return null;
        }
        if (named != null && named.member("value") != null) {
            String value = named.member("value").asString();
            if (value != null && !value.isEmpty()) {
                return value;
            }
        }
        return defaultName;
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
}
