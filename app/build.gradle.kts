import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.BuiltArtifactsLoader

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

// 发布签名：由环境变量注入（CI Secrets 或本地临时变量），缺省时 release 产出未签名 APK。
val releaseKeystorePath = providers.environmentVariable("IYANGO_KEYSTORE_PATH")
val releaseKeystorePassword = providers.environmentVariable("IYANGO_KEYSTORE_PASSWORD")
val releaseKeyAlias = providers.environmentVariable("IYANGO_KEY_ALIAS")
val releaseKeyPassword = providers.environmentVariable("IYANGO_KEY_PASSWORD")
val hasReleaseSigning = releaseKeystorePath.isPresent &&
    releaseKeystorePassword.isPresent &&
    releaseKeyAlias.isPresent &&
    releaseKeyPassword.isPresent

android {
    namespace = "com.gfs.iyango"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.gfs.iyango"
        minSdk = 26
        targetSdk = 36
        versionCode = 18
        versionName = "2.2.1"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath.get())
                storePassword = releaseKeystorePassword.get()
                keyAlias = releaseKeyAlias.get()
                keyPassword = releaseKeyPassword.get()
            }
        }
    }
    buildTypes {
        debug {
            // 测试包与稳定包可同时安装、互不覆盖（P0-08）。
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
            optimization {
                enable = true
            }
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            applicationIdSuffix = ".benchmark"
            versionNameSuffix = "-benchmark"
        }
    }
    buildFeatures {
        compose = true
    }
    androidResources {
        localeFilters += listOf("zh", "zh-rCN", "en")
    }
    packaging {
        resources {
            excludes += setOf(
                "DebugProbesKt.bin",
                "META-INF/*.version",
                "META-INF/*.kotlin_module",
                "META-INF/NOTICE*",
                "META-INF/LICENSE*",
                "kotlin/**",
            )
        }
    }
    testOptions.unitTests.isIncludeAndroidResources = true
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// AGP 9 内置 Kotlin：通过 kotlin.compilerOptions 设定字节码目标。
kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

composeCompiler {
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("compose_stability.conf"))
}

// 发布副本放到独立目录，保留原始 APK 与 output-metadata.json 的对应关系。
abstract class RenameReleaseApkTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val apkDir: DirectoryProperty

    @get:Internal
    abstract val artifactsLoader: Property<BuiltArtifactsLoader>

    @get:OutputDirectory
    abstract val releaseDir: DirectoryProperty

    @TaskAction
    fun copyReleaseApks() {
        val apks = requireNotNull(artifactsLoader.get().load(apkDir.get())) {
            "未找到 Release APK 的构建元数据"
        }.elements.map { File(it.outputFile) }
        check(apks.isNotEmpty() && apks.all { it.isFile && it.name.endsWith(".apk") }) {
            "Release APK 构建产物不完整"
        }
        val targetDir = releaseDir.get().asFile
        targetDir.mkdirs()
        val targetNames = apks.map { it.name.replaceFirst("app-release", "iYango-release") }
        apks.zip(targetNames).forEach { (apk, name) -> apk.copyTo(File(targetDir, name), overwrite = true) }
        targetDir.listFiles { file ->
            file.isFile && file.name.startsWith("iYango-release") && file.name.endsWith(".apk") &&
                file.name !in targetNames
        }?.forEach { check(it.delete()) { "无法移除旧 APK：${it.name}" } }
    }
}

val renameReleaseApk = tasks.register<RenameReleaseApkTask>("renameReleaseApk") {
    group = "build"
    description = "把发布 APK 复制为 iYango-release*.apk，不修改 AGP 原始产物"
    releaseDir.set(layout.buildDirectory.dir("outputs/release"))
}

androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    renameReleaseApk.configure {
        apkDir.set(variant.artifacts.get(SingleArtifact.APK))
        artifactsLoader.set(variant.artifacts.getBuiltArtifactsLoader())
    }
}

tasks.matching { it.name == "assembleRelease" }.configureEach {
    finalizedBy(renameReleaseApk)
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:domain"))
    implementation(project(":core:designsystem"))
    implementation(project(":data"))
    implementation(project(":feature:main"))
    implementation(project(":platform:android"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.window)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.work)
    ksp(libs.hilt.ext.compiler)
    implementation(libs.androidx.appfunctions)
    ksp(libs.androidx.appfunctions.compiler)
    // MainActivity 的 ThemeViewModel 经 hiltViewModel() 获取。
    implementation(libs.hilt.navigation.compose)

    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.compose.ui.tooling.preview)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
