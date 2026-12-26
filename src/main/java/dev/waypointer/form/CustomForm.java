package dev.waypointer.form;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Form with input elements (labels, text inputs, dropdowns, toggles, sliders) and a submit button. */
public final class CustomForm implements Form {

    public sealed interface Element permits Label, Input, Dropdown, Toggle, Slider {}
    public record Label(String text) implements Element {}
    public record Input(String label, String placeholder, String def) implements Element {}
    public record Dropdown(String label, List<String> options, int def, List<Icon> icons) implements Element {}
    public record Toggle(String label, boolean def) implements Element {}
    public record Slider(String label, float min, float max, float step, float def) implements Element {}

    /** Values aligned with the element indices (labels have null). */
    public static final class Response {
        private final List<Object> values;
        public Response(List<Object> values) { this.values = values; }
        public String input(int i) { Object v = values.get(i); return v == null ? "" : (String) v; }
        public int dropdown(int i) { Object v = values.get(i); return v == null ? 0 : (Integer) v; }
        public boolean toggle(int i) { Object v = values.get(i); return v != null && (Boolean) v; }
        public float slider(int i) { Object v = values.get(i); return v == null ? 0f : (Float) v; }
    }

    private final String title;
    private final List<Element> elements;
    private final Consumer<Response> handler;
    private final Runnable onClose;

    private CustomForm(Builder b) {
        this.title = b.title;
        this.elements = List.copyOf(b.elements);
        this.handler = b.handler;
        this.onClose = b.onClose;
    }

    public static Builder builder() { return new Builder(); }

    @Override public String title() { return title; }
    public List<Element> elements() { return elements; }
    public Consumer<Response> handler() { return handler; }
    public Runnable onClose() { return onClose; }

    /** Copy whose handler only runs while {@code allowed} is true (checked at submit time). */
    public CustomForm guarded(BooleanSupplier allowed) {
        Builder b = builder().title(title).onClose(onClose)
                .handler(r -> { if (allowed.getAsBoolean()) handler.accept(r); });
        b.elements.addAll(elements);
        return b.build();
    }

    /** Default values, used as the starting state of the Java GUI. */
    public List<Object> defaults() {
        List<Object> out = new ArrayList<>(elements.size());
        for (Element e : elements) {
            out.add(switch (e) {
                case Label l -> null;
                case Input in -> in.def() == null ? "" : in.def();
                case Dropdown d -> Math.max(0, Math.min(d.def(), d.options().size() - 1));
                case Toggle t -> t.def();
                case Slider s -> s.def();
            });
        }
        return out;
    }

    public static final class Builder {
        private String title = "";
        private final List<Element> elements = new ArrayList<>();
        private Consumer<Response> handler = r -> {};
        private Runnable onClose = () -> {};

        public Builder title(String t) { this.title = t; return this; }
        public Builder label(String text) { elements.add(new Label(text)); return this; }
        public Builder input(String label, String placeholder, String def) { elements.add(new Input(label, placeholder, def)); return this; }
        public Builder dropdown(String label, List<String> options, int def) { elements.add(new Dropdown(label, options, def, null)); return this; }
        /** Dropdown with an icon per option (only used by the Java GUI; Bedrock dropdowns are text only). */
        public Builder dropdown(String label, List<String> options, int def, List<Icon> icons) { elements.add(new Dropdown(label, options, def, icons)); return this; }
        public Builder toggle(String label, boolean def) { elements.add(new Toggle(label, def)); return this; }
        public Builder slider(String label, float min, float max, float step, float def) { elements.add(new Slider(label, min, max, step, def)); return this; }
        public Builder handler(Consumer<Response> h) { this.handler = h; return this; }
        public Builder onClose(Runnable r) { this.onClose = r == null ? () -> {} : r; return this; }
        public CustomForm build() { return new CustomForm(this); }
    }
}
