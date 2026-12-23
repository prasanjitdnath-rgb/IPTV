import java.util.Properties

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

// DB settings come from env vars (CI) or /db.properties (local).
fun dbProp(key: String, default: String = ""): String {
    System.getenv(key)?.takeIf { it.isNotBlank() }?.let { return it }
    val f = rootProject.file("db.properties")
    if (f.exists()) {
        val p = Properties()
        f.inputStream().use { p.load(it) }
        p.getProperty(key)?.takeIf { it.isNotBlank() }?.let { return it.trim() }
    }
    return default
}

fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "com.iptvsuite.core"
    compileSdk = 34

    defaultConfig {
        minSdk = 24
        buildConfigField("String", "DB_HOST", q(dbProp("DB_HOST")))
        buildConfigField("String", "DB_PORT", q(dbProp("DB_PORT", "3306")))
        buildConfigField("String", "DB_NAME", q(dbProp("DB_NAME")))
        buildConfigField("String", "DB_USER", q(dbProp("DB_USER")))
        buildConfigField("String", "DB_PASS", q(dbProp("DB_PASS")))
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // 5.1.x is the last MySQL driver line that works reliably on Android
    api("mysql:mysql-connector-java:5.1.49")
    api("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    api("androidx.core:core-ktx:1.13.1")
    api("androidx.webkit:webkit:1.11.0")
}
