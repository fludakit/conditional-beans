package io.github.fludakit.conditional.lite.fallback;

import io.github.fludakit.conditional.Conditional;
import io.github.fludakit.conditional.Fallback;
import io.github.fludakit.conditional.lite.fixtures.LiteFixtures;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Qualifier;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

public final class FallbackFixtures {
    private FallbackFixtures() {
    }

    public interface Service {
        String name();
    }

    @ApplicationScoped
    @Fallback
    public static class DefaultService implements Service {
        public String name() {
            return "default";
        }
    }

    @Dependent
    public static class CustomService implements Service {
        public String name() {
            return "custom";
        }
    }

    @Dependent
    @Fallback
    @Conditional(LiteFixtures.NeverEnabled.class)
    public static class DisabledDefault implements Service {
        public String name() {
            return "disabled";
        }
    }

    public record Label(String value) {
    }

    public record Token(String value) {
    }

    public record Message(String value) {
    }

    @Qualifier
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Region {
        String value();
    }

    @Dependent
    public static class Client {
        @Inject
        public Service service;

        @Inject
        @Region("east")
        public Label east;

        @Inject
        @Region("west")
        public Label west;

        public final Label label;

        @Inject
        public Client(Label label) {
            this.label = label;
        }
    }

    @Dependent
    public static class Defaults {
        @Produces
        @Fallback
        String message() {
            return "fallback";
        }

        @Produces
        String message = "regular";

        @Produces
        Message selected(String value) {
            return new Message(value);
        }

        @Produces
        @Fallback
        Label label = new Label("default");

        @Produces
        @Fallback
        @Region("east")
        Label east = new Label("default east");

        @Produces
        @Fallback
        @Region("west")
        Label west = new Label("default west");

        @Produces
        @Fallback
        Token token() {
            return new Token("default");
        }
    }

    @Dependent
    public static class Overrides {
        @Produces
        @Region("east")
        Label east = new Label("custom east");

        @Produces
        Label label() {
            return new Label("custom");
        }

        @Produces
        @Conditional(LiteFixtures.NeverEnabled.class)
        Token token = new Token("disabled");
    }
}
