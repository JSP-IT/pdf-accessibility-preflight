plugins {
    java
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(25) }
}

/** JavaFX has its own files for each system. The packages are made on the system they are for. */
val system = System.getProperty("os.name").lowercase()
val arm = System.getProperty("os.arch") in setOf("aarch64", "arm64")
val platform = when {
    system.startsWith("windows") -> "win"
    system.startsWith("mac") -> "mac"
    else -> "linux"
} + if (arm && !system.startsWith("windows")) "-aarch64" else ""

val javafx = configurations.create("javafx") { isTransitive = false }
configurations.compileOnly { extendsFrom(javafx) }
configurations.testImplementation { extendsFrom(javafx) }

dependencies {
    implementation(project(":cli"))
    listOf(libs.javafx.base, libs.javafx.graphics, libs.javafx.controls).forEach { module ->
        javafx(variantOf(module) { classifier(platform) })
    }
    testImplementation(project.dependencies.platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-serial", "-Werror"))
}

tasks.test {
    useJUnitPlatform()
    // Needs a screen: on a server run ./gradlew under xvfb-run.
    jvmArgs("--enable-native-access=ALL-UNNAMED", "-Dprism.order=sw")
    systemProperty("examples", rootProject.layout.projectDirectory.dir("examples").asFile.path)
    if (providers.gradleProperty("screenshots").isPresent) systemProperty("screenshots", rootProject.layout.projectDirectory.dir("docs/screenshots").asFile.path)
}

tasks.jar { archiveFileName = "pdf-preflight-desktop.jar" }

/** What is in the package: the libraries of the application, and JavaFX for this system. */
configurations.create("shipped") {
    extendsFrom(configurations.runtimeClasspath.get(), javafx)
    isCanBeConsumed = true
}

val packageName = "pdf-accessibility-preflight"
val javaTools = javaToolchains.compilerFor(java.toolchain).map { it.metadata.installationPath.dir("bin") }

val appFiles = tasks.register<Sync>("appFiles") {
    from(tasks.jar, configurations.runtimeClasspath)
    into(layout.buildDirectory.dir("package/app"))
}

val javafxFiles = tasks.register<Sync>("javafxFiles") {
    from(javafx)
    into(layout.buildDirectory.dir("package/javafx"))
}

/** A folder with the application and its own Java for the system where this is run. */
val appImage = tasks.register<Exec>("appImage") {
    group = "distribution"
    description = "Makes the package folder with jpackage"
    val out = layout.buildDirectory.dir("package/image")
    val files = layout.buildDirectory.dir("package/app")
    val fx = layout.buildDirectory.dir("package/javafx")
    val launcher = layout.projectDirectory.file("packaging/pdf-preflight.properties")
    val icon = layout.projectDirectory.file("packaging/icon." + if (platform.startsWith("win")) "ico" else if (platform.startsWith("mac")) "icns" else "png")
    dependsOn(appFiles, javafxFiles)
    inputs.dir(files).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(fx).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(launcher, icon)
    outputs.dir(out)
    // macOS does not accept a version that begins with zero. The application itself shows the right one.
    val version = project.version.toString().let { if (platform.startsWith("mac") && it.startsWith("0.")) "1.0.0" else it }
    val jar = tasks.jar.flatMap { it.archiveFileName }
    val tools = javaTools
    executable = "jpackage"
    doFirst {
        out.get().asFile.deleteRecursively()
        executable = tools.get().file("jpackage").asFile.path
        args(
            "--type", "app-image", "--dest", out.get().asFile.path, "--name", "pdf-accessibility-preflight", "--app-version", version,
            "--vendor", "JSP-IT Solutions", "--copyright", "Copyright 2026 JSP-IT Solutions", "--description", "PDF Accessibility Preflight",
            "--icon", icon.asFile.path, "--input", files.get().asFile.path, "--main-jar", jar.get(), "--main-class", "fi.jspit.pdfpreflight.desktop.PreflightApp",
            "--module-path", fx.get().asFile.path, "--add-modules", "javafx.controls,java.desktop,java.logging,java.xml,jdk.unsupported",
            "--java-options", "-Xmx1g", "--java-options", "--enable-native-access=javafx.graphics", "--add-launcher", "pdf-preflight=" + launcher.asFile.path,
        )
    }
}

val packageFile = packageName + "-" + project.version + "-" + mapOf("win" to "windows-x64", "linux" to "linux-x64", "linux-aarch64" to "linux-arm64", "mac" to "macos-x64", "mac-aarch64" to "macos-arm64").getValue(platform)

fun AbstractArchiveTask.contents() {
    dependsOn(appImage)
    // The launchers must stay executable.
    useFileSystemPermissions()
    archiveFileName = packageFile + "." + archiveExtension.get()
    destinationDirectory = rootProject.layout.projectDirectory.dir("dist")
    from(layout.buildDirectory.dir("package/image"))
    from(rootProject.files("LICENSE", "NOTICE", "THIRD-PARTY-NOTICES.txt", "docs/PACKAGE-README.txt")) { into(if (platform.startsWith("mac")) "" else packageName) }
    from(rootProject.file("licences")) { into(if (platform.startsWith("mac")) "licences" else "$packageName/licences") }
}

tasks.register<Zip>("packageZip") { contents() }
tasks.register<Tar>("packageTar") {
    compression = Compression.GZIP
    archiveExtension = "tar.gz"
    contents()
}
tasks.register("packageApp") {
    group = "distribution"
    description = "Makes the package file for this system into the folder dist"
    dependsOn(if (platform == "win") "packageZip" else "packageTar")
}
