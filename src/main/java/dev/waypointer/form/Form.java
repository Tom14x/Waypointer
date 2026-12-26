package dev.waypointer.form;

/**
 * Platform independent menu definition. Rendered as native Bedrock form (Floodgate/Cumulus)
 * for Bedrock players and as chest GUI for Java players. All callbacks run on the main thread.
 */
public sealed interface Form permits SimpleForm, CustomForm, ModalForm {
    String title();

    /**
     * Copy of a form whose actions only run while {@code allowed} is true at the moment of the click.
     * Forms can stay open for a long time (Bedrock), so permissions are checked again on use.
     */
    static Form guarded(Form form, java.util.function.BooleanSupplier allowed) {
        return switch (form) {
            case SimpleForm f -> f.guarded(allowed);
            case CustomForm f -> f.guarded(allowed);
            case ModalForm f -> f.guarded(allowed);
        };
    }
}
