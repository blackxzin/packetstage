plugins {
    application
    id("org.openjfx.javafxplugin") version "0.1.0"
}
javafx {
    version = "21.0.13.1"
    modules = listOf("javafx.controls")
}
dependencies {
    implementation(project(":engine"))
    implementation(project(":scenario-io"))
}
application {
    mainClass.set("io.github.blackxzin.packetstage.desktop.PacketStageApp")
}
tasks.named<JavaExec>("run") { workingDir = rootProject.projectDir }

tasks.processResources {
    from(rootProject.file("examples/dns-fallback.json"))
}
