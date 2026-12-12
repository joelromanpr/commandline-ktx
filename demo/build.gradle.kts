
plugins {
    kotlin("jvm")
    application
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":mcp-bridge"))
    implementation("com.google.code.gson:gson:2.13.2")
    testImplementation(kotlin("test"))
}

application {
    mainClass.set("com.joelromanpr.commandline.ktx.demo.DemoKt")
}

tasks.named<JavaExec>("run") {
    standardInput = System.`in`
}

tasks.test {
    useJUnitPlatform()
}

kotlin {
    jvmToolchain(17)
}

val textMain = "com.joelromanpr.commandline.ktx.demo.TextCommandsKt"

tasks.register<JavaExec>("textTools") {
    group = "application"
    description = "Run the nested text command demo."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set(textMain)
}

// Give the generated shell completions an executable to target.
val textLauncher = tasks.register<CreateStartScripts>("textLauncher") {
    applicationName = "text-tools"
    mainClass.set(textMain)
    classpath = tasks.startScripts.get().classpath
    outputDir = layout.buildDirectory.dir("textLauncher").get().asFile
}

distributions.main {
    contents.from(textLauncher) {
        into("bin")
        filePermissions { unix("rwxr-xr-x") }
    }
}
