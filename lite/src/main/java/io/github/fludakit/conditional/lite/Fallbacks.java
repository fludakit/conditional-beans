package io.github.fludakit.conditional.lite;

import io.github.fludakit.conditional.Fallback;
import io.github.fludakit.conditional.internal.Regular;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.NormalScope;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.ObservesAsync;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Default;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.Stereotype;
import jakarta.enterprise.inject.Typed;
import jakarta.enterprise.inject.Vetoed;
import jakarta.enterprise.inject.build.compatible.spi.ClassConfig;
import jakarta.enterprise.inject.build.compatible.spi.DeclarationConfig;
import jakarta.enterprise.inject.build.compatible.spi.MethodConfig;
import jakarta.enterprise.inject.build.compatible.spi.Types;
import jakarta.enterprise.lang.model.AnnotationInfo;
import jakarta.enterprise.lang.model.AnnotationMember;
import jakarta.enterprise.lang.model.AnnotationTarget;
import jakarta.enterprise.lang.model.declarations.ClassInfo;
import jakarta.enterprise.lang.model.types.Type;
import jakarta.enterprise.util.Nonbinding;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.inject.Qualifier;
import jakarta.inject.Scope;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/** Index eligible declarations, then narrow single injection points without removing any bean. */
final class Fallbacks {
    private record Binding(String name, Map<String, AnnotationMember> members) {
        static final Binding DEFAULT = new Binding(Default.class.getName(), Map.of());
    }

    private record Candidate(AnnotationTarget target, Set<Binding> qualifiers, boolean fallback, boolean alternative) {
    }

    private final Map<Type, Set<Candidate>> candidates = new ConcurrentHashMap<>();
    private final Set<Type> fallbackTypes = ConcurrentHashMap.newKeySet();
    private final Set<AnnotationTarget> regular = ConcurrentHashMap.newKeySet();

    void index(ClassInfo owner, Types types) {
        if (owner.isAbstract() || owner.hasAnnotation(Vetoed.class) || disabledAlternative(owner)) {
            return;
        }
        if (owner.annotations().stream().map(a -> a.declaration()).filter(Objects::nonNull).anyMatch(a ->
                a.hasAnnotation(NormalScope.class) || a.hasAnnotation(Scope.class) || a.hasAnnotation(Stereotype.class))) {
            index(owner, owner, types.ofClass(owner));
        }
        owner.methods().stream().filter(m -> m.hasAnnotation(Produces.class))
                .forEach(m -> index(owner, m, m.returnType()));
        owner.fields().stream().filter(f -> f.hasAnnotation(Produces.class))
                .forEach(f -> index(owner, f, f.type()));
    }

    private void index(ClassInfo owner, AnnotationTarget target, Type type) {
        if (disabledAlternative(target) && !owner.hasAnnotation(Priority.class)) {
            return;
        }
        Candidate candidate = new Candidate(target, qualifiers(target, true), target.hasAnnotation(Fallback.class),
                owner.hasAnnotation(Alternative.class) || target.hasAnnotation(Alternative.class));
        for (Type exposed : beanTypes(target, type)) {
            var matches = candidates.computeIfAbsent(exposed, ignored -> ConcurrentHashMap.newKeySet());
            matches.add(candidate);
            if (candidate.fallback() && fallbackTypes.add(exposed)) {
                matches.stream().filter(c -> !c.fallback()).map(Candidate::target).forEach(regular::add);
            } else if (!candidate.fallback() && fallbackTypes.contains(exposed)) {
                regular.add(target);
            }
        }
    }

    private boolean disabledAlternative(AnnotationTarget target) {
        return target.hasAnnotation(Alternative.class) && !target.hasAnnotation(Priority.class);
    }

    void configure(ClassConfig config) {
        if (regular.isEmpty() || config.info().hasAnnotation(Vetoed.class)) {
            return;
        }
        qualifyBean(config);
        for (var field : config.fields()) {
            qualifyBean(field);
            if (field.info().hasAnnotation(Inject.class)) {
                qualifyPoint(field, field.info().type());
            }
        }
        config.constructors().forEach(this::configureMethod);
        config.methods().forEach(this::configureMethod);
    }

    private void configureMethod(MethodConfig method) {
        qualifyBean(method);
        if (method.info().hasAnnotation(Inject.class) || method.info().hasAnnotation(Produces.class)
                || method.parameters().stream().anyMatch(p -> specialParameter(p.info()))) {
            for (var parameter : method.parameters()) {
                if (!specialParameter(parameter.info())) {
                    qualifyPoint(parameter, parameter.info().type());
                }
            }
        }
    }

    private boolean specialParameter(AnnotationTarget target) {
        return target.hasAnnotation(Observes.class) || target.hasAnnotation(ObservesAsync.class)
                || target.hasAnnotation(Disposes.class);
    }

    static void disable(ClassConfig config) {
        // Weld translates enhancement to ProcessAnnotatedType, where adding
        // @Vetoed alone is too late. An unselected alternative stays disabled.
        config.removeAllAnnotations().addAnnotation(Vetoed.class).addAnnotation(Alternative.class);
    }

    private void qualifyBean(DeclarationConfig config) {
        if (regular.contains(config.info())) {
            addRegular(config, qualifiers(config.info(), true));
        }
    }

    private void qualifyPoint(DeclarationConfig point, Type type) {
        if (!fallbackTypes.contains(type)) {
            return;
        }
        Set<Binding> required = qualifiers(point.info(), false);
        boolean fallback = false;
        int count = 0;
        for (Candidate candidate : candidates.get(type)) {
            if (!candidate.qualifiers().containsAll(required)) {
                continue;
            }
            if (candidate.alternative()) {
                return;
            }
            if (candidate.fallback()) {
                fallback = true;
            } else if (++count > 1) {
                return;
            }
        }
        if (fallback && count == 1) {
            addRegular(point, required);
        }
    }

    private void addRegular(DeclarationConfig config, Set<Binding> qualifiers) {
        if (qualifiers.contains(Binding.DEFAULT) && !config.info().hasAnnotation(Default.class)) {
            config.addAnnotation(Default.class);
        }
        config.addAnnotation(Regular.class);
    }

    private Set<Binding> qualifiers(AnnotationTarget target, boolean bean) {
        Set<Binding> result = new HashSet<>();
        for (AnnotationInfo annotation : target.annotations()) {
            if (annotation.declaration() == null || !annotation.declaration().hasAnnotation(Qualifier.class)
                    || annotation.name().equals(Any.class.getName())) {
                continue;
            }
            var members = new HashMap<>(annotation.members());
            annotation.declaration().methods().stream().filter(m -> m.hasAnnotation(Nonbinding.class))
                    .forEach(m -> members.remove(m.name()));
            result.add(new Binding(annotation.name(), members));
        }
        if (bean ? result.stream().allMatch(q -> q.name().equals(Named.class.getName()))
                : result.isEmpty() && !target.hasAnnotation(Any.class)) {
            result.add(Binding.DEFAULT);
        }
        return result;
    }

    private Set<Type> beanTypes(AnnotationTarget target, Type type) {
        Set<Type> result = new HashSet<>();
        collectTypes(type, result);
        if (target.hasAnnotation(Typed.class)) {
            var allowed = target.annotation(Typed.class).member("value").asArray().stream()
                    .map(AnnotationMember::asType).collect(Collectors.toSet());
            result.retainAll(allowed);
        }
        return result;
    }

    private void collectTypes(Type type, Set<Type> result) {
        if (type == null || (type.isClass() && type.asClass().declaration().name().equals(Object.class.getName()))
                || !result.add(type)) {
            return;
        }
        if (type.isClass() || type.isParameterizedType()) {
            ClassInfo declaration = type.isClass() ? type.asClass().declaration()
                    : type.asParameterizedType().declaration();
            collectTypes(declaration.superClass(), result);
            declaration.superInterfaces().forEach(i -> collectTypes(i, result));
        }
    }
}
