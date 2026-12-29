plugins {
    java
}

group = "dev.waypointer"
// version comes from gradle.properties; CI overrides it with -Pversion=<tag>

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.opencollab.dev/main/")
}

dependencies {
    // Only stable Bukkit/Paper API is used (no NMS, no CraftBukkit, no InventoryView),
    // so the jar keeps working on newer Paper releases without recompiling.
    compileOnly("io.papermc.paper:paper-api:1.21.4-R0.1-SNAPSHOT")
    // Official Floodgate API (includes Cumulus forms). softdepend: classes that use it
    // are only loaded when Floodgate is installed.
    compileOnly("org.geysermc.floodgate:api:2.2.4-SNAPSHOT")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.release.set(21)
}

tasks.processResources {
    filteringCharset = "UTF-8"
    // without this, a changed version doesn't rebuild plugin.yml (stale version in local builds)
    inputs.property("version", project.version.toString())
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

tasks.jar {
    // Constant file name: a redeploy just replaces plugins/Waypointer.jar
    // (the version is inside plugin.yml and shown by /version Waypointer).
    archiveFileName.set("Waypointer.jar")
    // No NMS is used: tell Paper not to remap the jar (faster start, no copy in plugins/.paper-remapped)
    manifest {
        attributes("paperweight-mappings-namespace" to "mojang")
    }
}
