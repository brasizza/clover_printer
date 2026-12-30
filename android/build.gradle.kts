import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

// As versões do AGP e do Kotlin vêm do app que usa o plugin. Por isso não há
// `buildscript` aqui: fixar um AGP impediria apps com Gradle mais antigo.
group = "br.com.brasizza.marcus.clover_printer"
version = "1.0-SNAPSHOT"

plugins {
    id("com.android.library")
}

// O AGP 9 pode trazer o Kotlin embutido. O AGP 8 precisa do plugin separado.
if (extensions.findByName("kotlin") == null) {
    apply(plugin = "org.jetbrains.kotlin.android")
}

android {
    namespace = "br.com.brasizza.marcus.clover_printer"

    // O SDK 343 da Clover exige compileSdk 35 ou maior.
    compileSdk = 36

    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        getByName("main") { java.srcDirs("src/main/kotlin") }
        getByName("test") { java.srcDirs("src/test/kotlin") }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.maxParallelForks = 2 }
    }
}

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation("com.clover.sdk:clover-android-sdk:343") {
        // O SDK trava o gson em 2.9.1 (`strictly`) e quebraria apps que usam
        // outra versão. Ele volta logo abaixo, sem a trava.
        exclude(group = "com.google.code.gson", module = "gson")
    }
    implementation("com.google.code.gson:gson:2.9.1")
    implementation("com.google.zxing:core:3.5.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}
