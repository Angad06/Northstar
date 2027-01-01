group = "app.spicetify"

patches {
    about {
        name = "Northstar"
        description = "Combined Spotify customization patches for Morphe: Spicetify Android patches + southstar21 Liquid Glass & Material 3 Expressive floating navigation bar + Spicy EX animated synced lyrics & player cards."
        source = "https://github.com/lullakhau/Northstar"
        author = "Angad06 (Northstar), amarinne (Spicy EX), lullakhau"
        contact = "na"
        website = "https://github.com/lullakhau/Northstar"
        license = "AGPLv3"
    }
}

// Separate configuration so gson is available at runtime for the
// generatePatchesList task but never bundled into the APK.
val patchListGeneratorClasspath = configurations.create("patchListGeneratorClasspath")

dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation(libs.morphe.patcher)
    compileOnly(libs.gson)
    patchListGeneratorClasspath(libs.gson)
}

sourceSets.test {
    java.srcDir(rootProject.file("scripts"))
}

tasks.named<JavaCompile>("compileTestJava") {
    sourceCompatibility = "21"
    targetCompatibility = "21"
}

tasks.named<org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile>("compileTestKotlin") {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
}

tasks {
    register<JavaExec>("generatePatchesList") {
        description = "Build patch with patch list"

        dependsOn("buildAndroid")

        classpath = sourceSets["main"].runtimeClasspath + patchListGeneratorClasspath
        mainClass.set("util.PatchListGeneratorKt")
        doFirst {
            val mpp = layout.buildDirectory.file("libs/patches-${project.version}.mpp").get().asFile
            args(mpp.absolutePath)
        }
    }

    // Used by gradle-semantic-release-plugin.
    publish {
        dependsOn("generatePatchesList")
    }
}

tasks.test {
    useJUnitPlatform()
    dependsOn("testArtifactVerifier")
}

tasks.register<JavaExec>("testArtifactVerifier") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("VerifySharingDexTest")
}

val nativeBridgeOutput = layout.buildDirectory.dir("generated/native-settings")
val nativeBridgeAssembler = configurations.create("nativeBridgeAssembler")
dependencies {
    nativeBridgeAssembler("com.github.MorpheApp.smali:smali:a68ae1212f")
}
val assembleNativeSettings = tasks.register<JavaExec>("assembleNativeSettings") {
    classpath = nativeBridgeAssembler
    mainClass.set("com.android.tools.smali.smali.Main")
    inputs.dir("src/main/smali")
    outputs.dir(nativeBridgeOutput)
    doFirst { nativeBridgeOutput.get().dir("extensions").asFile.mkdirs() }
    args("assemble", "src/main/smali", "--api", "24", "--output",
        nativeBridgeOutput.get().file("extensions/settings.dex").asFile.absolutePath)
}
sourceSets.main { resources.srcDir(assembleNativeSettings) }

tasks.named<JavaCompile>("compileJava") {
    sourceCompatibility = "11"
    targetCompatibility = "11"
}

tasks.register<JavaExec>("testSettingsArtifactVerifier") {
    description = "Check settings verifier refusal cases against a privately supplied combined APK"
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("VerifySettingsDexTest")
    doFirst {
        args(providers.gradleProperty("settingsApk").get())
    }
}
