plugins {
    java
    application
    id("com.gradleup.shadow") version "9.6.1"
}

group = "com.ec_2025_1"
version = "1.0"

repositories { mavenCentral() }

dependencies {
    val pi4jVersion = "4.0.2"

    implementation("com.google.firebase:firebase-admin:9.12.0")
    implementation("io.javalin:javalin:7.3.0")
    runtimeOnly("org.slf4j:slf4j-simple:2.0.17")

    testImplementation(platform("org.junit:junit-bom:6.0.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    implementation("com.pi4j:pi4j-core:$pi4jVersion")
    runtimeOnly("com.pi4j:pi4j-plugin-raspberrypi:$pi4jVersion")
    runtimeOnly("com.pi4j:pi4j-plugin-gpiod:$pi4jVersion")
}

java { toolchain { languageVersion.set(JavaLanguageVersion.of(25)) } }

application { mainClass.set("com.ec_2025_1.urna.Program") }

tasks.jar {
    manifest {
        attributes(
            "Main-Class" to application.mainClass.get()
        )
    }
}

tasks.test { useJUnitPlatform() }

tasks.register<JavaExec>("configurarCandidatos") {
    group = "application"
    description = "Valida e configura os candidatos da eleição"

    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.ec_2025_1.urna.importador.ConfigurarCandidatos")

    workingDir = projectDir
}
tasks.register<JavaExec>("configurarNumerosCandidatos") {
    group = "application"
    description = "Configura as reservas dos numeros dos candidatos"

    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set(
        "com.ec_2025_1.urna.importador.ConfigurarNumerosCandidatos"
    )

    workingDir = projectDir
}

tasks.register<JavaExec>("limparDadosVotacao") {
    group = "application"
    description = "Simula ou executa a limpeza dos dados de votacao"

    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.ec_2025_1.urna.importador.LimparDadosVotacao")

    workingDir = projectDir
}

