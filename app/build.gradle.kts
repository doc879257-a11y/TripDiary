import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Properties
import java.util.concurrent.TimeUnit

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val apiBaseUrl: String = localProps.getProperty("API_BASE_URL", "http://10.0.2.2:3000/api/").trim()

android {
    namespace = "com.example.mytrip"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.mytrip"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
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
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)

    // Jetpack Lifecycle, Fragment & Coroutines
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.livedata.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.kotlinx.coroutines.android)

    // Room Database + KSP
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Gson for Room TypeConverters & Retrofit
    implementation(libs.gson)

    // Retrofit + OkHttp (Backend API & Google Maps Platform)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)

    // Coil Image Loader (Google Places Photos + URIs + Drawables)
    implementation(libs.coil)

    // OpenStreetMap (OSMDroid - 100% Free, no API key needed)
    implementation(libs.osmdroid)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}

val myTripBackendDirPath: String = rootProject.file("backend").absolutePath
val myTripSdkDirPath: String = localProps.getProperty("sdk.dir", "").trim()

val startMyTripBackendAndAdb = tasks.register("startMyTripBackendAndAdb") {
    outputs.upToDateWhen { false }
    val backendDirPath = myTripBackendDirPath
    val sdkDirPath = myTripSdkDirPath

    doLast {
        fun isPortOpen(port: Int): Boolean = try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress("127.0.0.1", port), 400)
                true
            }
        } catch (_: Exception) {
            false
        }

        // 1. Tự động khởi chạy Backend Node.js (SQL Server) nếu cổng 3000 chưa chạy
        if (isPortOpen(3000)) {
            println("[MyTrip] Backend API đã chạy sẵn tại http://localhost:3000")
        } else {
            val backendDir = File(backendDirPath)
            val serverJs = File(backendDir, "src/server.js")
            val nodeCandidates = listOf(
                File("D:\\Program Files\\nodejs\\node.exe"),
                File("C:\\Program Files\\nodejs\\node.exe")
            )
            val nodeExe = nodeCandidates.firstOrNull { it.exists() }?.absolutePath ?: "node"

            if (serverJs.exists()) {
                try {
                    val logFile = File(backendDir, "backend.log")
                    val cmd = listOf(
                        "powershell.exe",
                        "-NoProfile",
                        "-WindowStyle", "Hidden",
                        "-Command",
                        "Start-Process -FilePath '$nodeExe' -ArgumentList 'src/server.js' -WorkingDirectory '${backendDir.absolutePath}' -WindowStyle Hidden -RedirectStandardOutput '${logFile.absolutePath}' -RedirectStandardError '${File(backendDir, "backend_err.log").absolutePath}'"
                    )
                    ProcessBuilder(cmd).start().waitFor(5, TimeUnit.SECONDS)

                    var ready = false
                    for (i in 1..15) {
                        if (isPortOpen(3000)) {
                            ready = true
                            break
                        }
                        Thread.sleep(250)
                    }
                    if (ready) {
                        println("[MyTrip] Đã tự động khởi chạy Backend SQL Server tại http://localhost:3000")
                    } else {
                        println("[MyTrip] Đã gửi lệnh khởi chạy Backend (xem backend/backend.log nếu chưa lên cổng 3000).")
                    }
                } catch (e: Exception) {
                    println("[MyTrip] Không thể tự động bật Backend: ${e.message}")
                }
            }
        }

        // 2. Tự động chạy adb reverse tcp:3000 tcp:3000 cho điện thoại cắm USB
        val adbCandidates = buildList {
            if (sdkDirPath.isNotEmpty()) {
                add(File(sdkDirPath, "platform-tools/adb.exe"))
                add(File(sdkDirPath, "platform-tools/adb"))
            }
            add(File("C:\\Users\\Admin\\AppData\\Local\\Android\\Sdk\\platform-tools\\adb.exe"))
        }
        val adbExe = adbCandidates.firstOrNull { it.exists() }?.absolutePath ?: "adb"
        try {
            val proc = ProcessBuilder(adbExe, "reverse", "tcp:3000", "tcp:3000")
                .redirectErrorStream(true)
                .start()
            val finished = proc.waitFor(5, TimeUnit.SECONDS)
            if (finished && proc.exitValue() == 0) {
                println("[MyTrip] Đã tự động chạy adb reverse tcp:3000 tcp:3000")
            }
        } catch (_: Exception) {
            // Bỏ qua nếu chưa cắm điện thoại USB (ví dụ chỉ build APK hoặc chạy Emulator)
        }
    }
}

tasks.matching { it.name == "assembleDebug" || it.name == "installDebug" }.configureEach {
    dependsOn(startMyTripBackendAndAdb)
}
