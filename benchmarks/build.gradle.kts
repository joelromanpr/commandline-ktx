plugins {
    kotlin("jvm")
    application
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":library"))
    val jmhVersion = "1.37"
    implementation("org.openjdk.jmh:jmh-core:$jmhVersion")
    annotationProcessor("org.openjdk.jmh:jmh-generator-annprocess:$jmhVersion")
}

kotlin {
    jvmToolchain(17)
}

application {
    mainClass.set("org.openjdk.jmh.Main")
}
