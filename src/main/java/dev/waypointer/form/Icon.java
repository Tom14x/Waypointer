package dev.waypointer.form;

import org.bukkit.Material;

/**
 * Icon of a button: a Java item material for the chest GUI and a Bedrock texture
 * path (e.g. "textures/items/ender_pearl") or http(s) URL for native forms.
 */
public record Icon(Material java, String bedrock) {

    public static final Icon NONE = new Icon(Material.PAPER, "");

    public boolean hasBedrockImage() {
        return bedrock != null && !bedrock.isBlank();
    }

    public boolean bedrockIsUrl() {
        return bedrock != null && (bedrock.startsWith("http://") || bedrock.startsWith("https://"));
    }
}
