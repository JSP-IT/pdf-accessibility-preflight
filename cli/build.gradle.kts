plugins {
    `java-library`
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(25) }
}

tasks.withType<JavaCompile>().configureEach {
    // The command line works in the older long-term Java too.
    options.release = 21
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-serial", "-Werror"))
}

dependencies {
    implementation(libs.pdfbox)
    implementation(libs.gson)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.jar { archiveFileName = "pdf-preflight-core.jar" }

tasks.processResources {
    val properties = mapOf("version" to project.version.toString())
    inputs.properties(properties)
    filesMatching("**/version.properties") { expand(properties) }
}

tasks.test {
    useJUnitPlatform()
    maxHeapSize = "512m"
    systemProperty("examples", rootProject.layout.projectDirectory.dir("examples").asFile.path)
    // ./gradlew :cli:test -PwriteExamples --tests "*ExamplesTest*" writes the synthetic documents and reports again.
    if (providers.gradleProperty("writeExamples").isPresent) systemProperty("writeExamples", "true")
}

/** One file that needs only Java: java -jar pdf-preflight-<version>.jar */
val cliJar = tasks.register<Jar>("cliJar") {
    group = "build"
    description = "The command line with its libraries in one file"
    archiveBaseName = "pdf-preflight"
    from(sourceSets.main.get().output)
    from(configurations.runtimeClasspath.map { files -> files.filter { it.name.endsWith(".jar") }.map { zipTree(it) } }) {
        exclude("META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/DEPENDENCIES", "META-INF/MANIFEST.MF", "META-INF/maven/**", "META-INF/versions/**", "module-info.class")
    }
    from(rootProject.files("LICENSE", "NOTICE", "THIRD-PARTY-NOTICES.txt")) { into("META-INF") }
    from(rootProject.files("licences/pdfbox-LICENSE.txt", "licences/fontbox-LICENSE.txt")) { into("META-INF/licences") }
    manifest { attributes("Main-Class" to "fi.jspit.pdfpreflight.Main", "Implementation-Version" to project.version) }
    duplicatesStrategy = DuplicatesStrategy.FAIL
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

tasks.assemble { dependsOn(cliJar) }
