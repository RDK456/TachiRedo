import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.4.20"
    kotlin("plugin.compose") version "2.4.20"
    kotlin("plugin.serialization") version "2.4.20"
    id("org.jetbrains.compose") version "1.13.0"
}

dependencies {
    implementation("com.google.zxing:core:3.4.1")
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-protobuf:1.11.0")
    implementation("io.coil-kt.coil3:coil-compose:3.5.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.5.0")
    implementation("com.squareup.okhttp3:okhttp:5.3.2")
    implementation("com.squareup.okhttp3:okhttp-brotli:5.3.2")
    // The same sources as the phone app: keep this in step with gradle/libs.versions.toml
    implementation("com.github.clquwu:kotatsu-parsers-redo:d036a84e90")
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(17)
    // Plain Kotlin the phone app has too
    sourceSets["main"].kotlin.srcDir("../app/src/main/java/app/tachiredo/shared")
}

compose.desktop {
    application {
        mainClass = "app.tachiredo.desktop.MainKt"
        // Made by FastStart on the reader's own PC; Java carries on without it while it is missing
        jvmArgs("-Xshare:auto", "-XX:SharedArchiveFile=\$APPDIR/app.jsa")
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "TachiRedo"
            windows { iconFile.set(project.file("src/main/resources/icon.ico")) }
            packageVersion = "1.0.0"
            appResourcesRootDir.set(project.layout.projectDirectory.dir("resources"))
            modules("java.instrument", "java.naming", "java.net.http", "jdk.crypto.ec", "jdk.httpserver", "jdk.unsupported")
        }
    }
}

tasks.test {
    useJUnitPlatform()
}
