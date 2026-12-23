plugins {
    java
}

group = "com.drewburr"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

// Built against the oldest supported version. The same jar runs on 26.4.
val paperApi = providers.gradleProperty("paperApi").orElse("26.3.build.277-stable")
val strictWarnings = !providers.gradleProperty("paperApi").isPresent

dependencies {
    compileOnly("io.papermc.paper:paper-api:${paperApi.get()}")
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks {
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.add("-Xlint:all,-processing,-classfile")
        // Newer APIs deprecate calls that the oldest supported version still needs.
        if (!strictWarnings) options.compilerArgs.add("-Xlint:-removal") else options.compilerArgs.add("-Werror")
    }
    processResources {
        val props = mapOf("version" to project.version.toString())
        inputs.properties(props)
        filesMatching("paper-plugin.yml") { expand(props) }
    }
    test { useJUnitPlatform() }
}
