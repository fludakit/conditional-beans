package io.github.fludakit.conditional.internal;

import jakarta.enterprise.util.AnnotationLiteral;
import jakarta.inject.Qualifier;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Internal qualifier for narrowing a single injection point without hiding fallback beans. */
@Qualifier
@Retention(RetentionPolicy.RUNTIME)
public @interface Regular {
    final class Literal extends AnnotationLiteral<Regular> implements Regular {
        public static final Literal INSTANCE = new Literal();

        private Literal() {
        }
    }
}
