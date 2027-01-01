extension {
    name = "extensions/spotify.mpe"
}

android {
    namespace = "app.spicetify.extension.spotify"
    defaultConfig.minSdk = 24
    testOptions.unitTests.isIncludeAndroidResources = true
    testOptions.unitTests.isReturnDefaultValues = true
    testOptions.unitTests.all {
        it.maxHeapSize = "1g"
    }

    lint {
        abortOnError = false
    }

    sourceSets["main"].java.directories.addAll(
        listOf(
            "../shared/src/main/java",
            "../shared/src/bar/java",
            "../shared/src/spicy/java",
        ),
    )

    packaging {
        resources {
            excludes += listOf(
                "META-INF/CONTRIBUTORS.md",
                "META-INF/LICENSE.md",
                "META-INF/DEPENDENCIES",
                "com/atilika/kuromoji/unidic/*.bin",
                "org/apache/tika/langdetect/charsoup/*.bin",
            )
        }
    }
}

dependencies {
    compileOnly("io.reactivex.rxjava3:rxjava:3.1.10")
    compileOnly("androidx.annotation:annotation:1.9.1")
    implementation("com.google.code.gson:gson:2.13.1")
    implementation("com.squareup.okhttp3:okhttp:5.0.0")
    implementation("org.apache.tika:tika-langdetect-charsoup-core:4.0.0")
    implementation("com.atilika.kuromoji:kuromoji-unidic:0.9.0")
    implementation("com.belerweb:pinyin4j:2.5.1")
    testImplementation("io.reactivex.rxjava3:rxjava:3.1.10")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.17")
}
