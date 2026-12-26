package dev.waypointer.form;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Yes/No dialog. The handler gets true for button 1, false for button 2. */
public record ModalForm(String title, String content, String button1, String button2,
                        Consumer<Boolean> handler, Runnable onClose) implements Form {

    public ModalForm {
        if (onClose == null) onClose = () -> {};
    }

    /** Copy whose handler only runs while {@code allowed} is true (checked at click time). */
    public ModalForm guarded(BooleanSupplier allowed) {
        return new ModalForm(title, content, button1, button2, v -> { if (allowed.getAsBoolean()) handler.accept(v); }, onClose);
    }
}
