// 감지기: Android 의존성 없는 순수 Kotlin. WAV 파일로 단위 테스트(./gradlew :detector:test)
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.test {
    // 실제 녹음 평가(RealNightEvalTest): GOYO_EVAL_DIR가 없으면 건너뜀
    systemProperty("goyo.eval.dir", System.getenv("GOYO_EVAL_DIR") ?: "")
    systemProperty("goyo.eval.sweep", System.getenv("GOYO_EVAL_SWEEP") ?: "")
    maxHeapSize = "2g"
    testLogging { showStandardStreams = true }
}
