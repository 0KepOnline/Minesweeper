plugins {
    id("java")
}

group = "net.scenariopla"
version = "1.0.0"

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:5.10.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    compileOnly(files("libs/craftbukkit-1.5.2-R1.0.jar"))
    implementation("com.mageddo.jvmattach:jvm-attach:1.0.0")
    implementation("org.ow2.asm:asm:5.2")
    implementation("org.ow2.asm:asm-tree:5.2")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(8)
    options.compilerArgs.add("-Xlint:-options")
}

tasks.jar {
    archiveBaseName.set(rootProject.name)

    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(configurations.runtimeClasspath.get().filter { it.isFile }.map { zipTree(it) })
    exclude("META-INF/MANIFEST.MF", "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/INDEX.LIST")

    manifest {
        attributes (
            "Build-Jdk-Spec" to "8",
            "Implementation-Title" to rootProject.name,
            "Specification-Title" to rootProject.name,
            "Implementation-Version" to project.version,
            "Specification-Version" to project.version,
            "Agent-Class" to "net.scenariopla.minesweeper.agent.MinesweeperAgent",
            "Can-Redefine-Classes" to "true",
            "Can-Retransform-Classes" to "true"
        )
    }
}

tasks.test {
    useJUnitPlatform()
}
