subprojects {
    group = "io.github.blackxzin.packetstage"
    version = "0.1.0"
    repositories { mavenCentral() }
    apply(plugin = "java")
    extensions.configure<JavaPluginExtension> {
        toolchain { languageVersion.set(JavaLanguageVersion.of(21)) }
    }
    dependencies {
        "testImplementation"(platform("org.junit:junit-bom:5.11.3"))
        "testImplementation"("org.junit.jupiter:junit-jupiter")
        "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
    }
    tasks.withType<Test> { useJUnitPlatform() }
    tasks.withType<JavaCompile> { options.encoding = "UTF-8" }
}
