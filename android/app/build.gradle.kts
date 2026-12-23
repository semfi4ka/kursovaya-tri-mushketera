import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.kursach"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.kursach"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.maplibre)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}

val localProperties = Properties()
rootProject.file("local.properties").inputStream().use { localProperties.load(it) }
val dockerExecutable = localProperties.getProperty("docker.executable", "docker")

val startLocalDatabase = tasks.register<org.gradle.api.tasks.Exec>("startLocalDatabase") {
    group = "application"
    description = "Starts the local MySQL database with Docker Compose."
    workingDir(rootProject.projectDir.parentFile)
    commandLine(
        dockerExecutable, "compose", "up", "--detach", "--wait", "--wait-timeout", "120", "mysql"
    )
}

val sdkPath = localProperties.getProperty("sdk.dir")
    ?: error("Android SDK path is missing from local.properties")
val adbName = if (System.getProperty("os.name").lowercase().contains("windows")) "adb.exe" else "adb"
val adb = File(sdkPath).resolve("platform-tools").resolve(adbName)

val forwardLocalApiPort = tasks.register("forwardLocalApiPort") {
    val adbPath = adb.absolutePath
    group = "application"
    description = "Forwards the local REST API port to connected Android devices."
    dependsOn(startLocalDatabase)
    doLast {
        val list = ProcessBuilder(adbPath, "devices").redirectErrorStream(true).start()
        val output = list.inputStream.bufferedReader().use { it.readText() }
        check(list.waitFor() == 0) { output }
        val devices = output.lineSequence().filter { it.endsWith("\tdevice") }
            .map { it.substringBefore('\t') }.toList()
        val emulators = devices.filter { it.startsWith("emulator-") }
        val targets = if (devices.size == 1) devices else emulators
        check(targets.isNotEmpty()) { "Start an Android emulator or connect a single device." }
        for (serial in targets) {
            val reverse = ProcessBuilder(adbPath, "-s", serial, "reverse", "tcp:8080", "tcp:18081")
                .redirectErrorStream(true).start()
            val result = reverse.inputStream.bufferedReader().use { it.readText() }
            check(reverse.waitFor() == 0) { result }
            logger.lifecycle("Local API connected to $serial")
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(forwardLocalApiPort)
}
