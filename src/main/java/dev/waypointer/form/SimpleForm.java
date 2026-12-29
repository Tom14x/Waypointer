package dev.waypointer.form;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Title, content text and a list of buttons (Bedrock "ActionForm"). */
public final class SimpleForm implements Form {

    /** text may contain "\n": Bedrock shows it as second line, Java uses the first line as name and the rest as lore. */
    public record Button(String text, Icon icon, Runnable action) {}

    private final String title;
    private final String content;
    private final List<Button> buttons;
    private final Runnable onClose;
    /** Java only: fixed chest size and one slot per button (null = buttons in a row, see SimpleGui). */
    private final int javaRows;
    private final int[] javaSlots;

    private SimpleForm(Builder b) {
        this.title = b.title;
        this.content = b.content;
        this.buttons = List.copyOf(b.buttons);
        this.onClose = b.onClose;
        boolean fits = b.javaSlots != null && b.javaSlots.length == buttons.size();
        this.javaRows = fits ? b.javaRows : 0;
        this.javaSlots = fits ? b.javaSlots.clone() : null;
    }

    public static Builder builder() { return new Builder(); }

    @Override public String title() { return title; }
    public String content() { return content; }
    public List<Button> buttons() { return buttons; }
    public Runnable onClose() { return onClose; }
    public int javaRows() { return javaRows; }
    public int[] javaSlots() { return javaSlots == null ? null : javaSlots.clone(); }

    /** Copy whose button actions only run while {@code allowed} is true (checked at click time). */
    public SimpleForm guarded(BooleanSupplier allowed) {
        Builder b = builder().title(title).content(content).onClose(onClose);
        for (Button x : buttons) b.button(x.text(), x.icon(), () -> { if (allowed.getAsBoolean()) x.action().run(); });
        if (javaSlots != null) b.javaLayout(javaRows, javaSlots);
        return b.build();
    }

    public static final class Builder {
        private String title = "";
        private String content = "";
        private final List<Button> buttons = new ArrayList<>();
        private Runnable onClose = () -> {};
        private int javaRows;
        private int[] javaSlots;

        public Builder title(String t) { this.title = t; return this; }
        public Builder content(String c) { this.content = c == null ? "" : c; return this; }
        public Builder button(String text, Icon icon, Runnable action) {
            buttons.add(new Button(text, icon == null ? Icon.NONE : icon, action));
            return this;
        }
        public Builder onClose(Runnable r) { this.onClose = r == null ? () -> {} : r; return this; }
        /**
         * Java chest layout: {@code rows} rows, button i in slot {@code slots[i]}. Ignored if the
         * number of slots doesn't match the buttons. Bedrock shows the buttons as a normal list.
         */
        public Builder javaLayout(int rows, int... slots) {
            this.javaRows = Math.max(1, Math.min(6, rows));
            this.javaSlots = slots;
            return this;
        }
        public SimpleForm build() { return new SimpleForm(this); }
    }
}
