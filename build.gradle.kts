plugins {
    java
}

group = "com.chestbutler"
version = "0.2.0"

val hytaleRoot = System.getenv("HYTALE_ROOT")
    ?: "${System.getProperty("user.home").replace('\\', '/')}/AppData/Roaming/Hytale"

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

repositories {
    mavenCentral()
}

dependencies {
    compileOnly(files("$hytaleRoot/install/release/package/game/latest/Server/HytaleServer.jar"))
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

tasks.register<Copy>("deployMod") {
    dependsOn(tasks.jar)
    doFirst {
        fileTree("$hytaleRoot/UserData/Mods") { include("ChestButler-*.jar") }.forEach { it.delete() }
    }
    from(tasks.jar)
    into("$hytaleRoot/UserData/Mods")
}
