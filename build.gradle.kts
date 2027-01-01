import com.vanniktech.maven.publish.AndroidSingleVariantLibrary
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.SourcesJar
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.detekt)
    jacoco
    // Dokka must come after com.android.library, or it silently skips the module (Kotlin/dokka#4415).
    alias(libs.plugins.dokka)
    alias(libs.plugins.maven.publish)
    alias(libs.plugins.versions)
    alias(libs.plugins.android.bcv.bridge)
    alias(libs.plugins.screenshot)
}

group = "me.haroldmartin"
version = "0.7.0"

android {
    namespace = "me.haroldmartin.riso"
    // Compose 1.13.1's AARs require compileSdk 37.1 or later.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    resourcePrefix = "riso_"
    experimentalProperties["android.experimental.enableScreenshotTest"] = true

    defaultConfig {
        // Compose 1.13.1's AARs need 24. The date and time pickers use java.time, which is part of Android from 26.
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        debug {
            enableUnitTestCoverage = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
    }
}

kotlin {
    explicitApi()
    compilerOptions {
        jvmTarget = JvmTarget.JVM_21
    }
}

dependencies {
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.ui.graphics)
    api(libs.androidx.compose.foundation)
    api(libs.androidx.compose.material3)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)

    // Previews live only in the screenshot tests, so consumers don't inherit the tooling.
    screenshotTestImplementation(libs.screenshot.validation.api)
    screenshotTestImplementation(libs.androidx.compose.ui.tooling)
    screenshotTestImplementation(libs.androidx.compose.ui.tooling.preview)

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.junit)
    testImplementation(kotlin("test"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.compose.ui.test.manifest)

    detektPlugins(libs.detekt.rules.ktlint.wrapper)
    detektPlugins(libs.detekt.rules.compose)
    detektPlugins(libs.detekt.rules.hbmartin)
}

detekt {
    allRules = true
    config.setFrom(files("config/detekt/detekt.yml"))
    buildUponDefaultConfig = true
}

mavenPublishing {
    configure(
        AndroidSingleVariantLibrary(
            javadocJar = JavadocJar.Dokka("dokkaGeneratePublicationHtml"),
            sourcesJar = SourcesJar.Sources(),
            variant = "release",
        ),
    )
    publishToMavenCentral()
    signAllPublications()
    coordinates("me.haroldmartin", "riso-compose", version as String)

    pom {
        name.set("Riso Compose")
        description.set("A Jetpack Compose design system for e-ink displays.")
        inceptionYear.set("2026")
        url.set("https://github.com/hbmartin/Riso-Compose")
        licenses {
            license {
                name.set("GNU General Public License v3.0")
                url.set("https://www.gnu.org/licenses/gpl-3.0.txt")
                distribution.set("https://www.gnu.org/licenses/gpl-3.0.txt")
            }
        }
        developers {
            developer {
                id.set("hmartin")
                name.set("Harold Martin")
                url.set("https://github.com/hbmartin/")
            }
        }
        scm {
            url.set("https://github.com/hbmartin/Riso-Compose/")
            connection.set("scm:git:git://github.com/hbmartin/Riso-Compose.git")
            developerConnection.set("scm:git:ssh://git@github.com/hbmartin/Riso-Compose.git")
        }
    }
}

dokka {
    dokkaPublications.html {
        moduleName.set("Riso Compose")
        moduleVersion.set(project.version.toString())
    }
    // Configure every source set rather than named("release"), which fails at configuration time (Kotlin/dokka#4499).
    dokkaSourceSets.configureEach {
        sourceLink {
            localDirectory.set(file("src/main/kotlin"))
            remoteUrl("https://github.com/hbmartin/Riso-Compose/tree/main/src/main/kotlin")
            remoteLineSuffix.set("#L")
        }
    }
}

tasks.withType<Test>().configureEach {
    // Robolectric loads classes through its own class loader; without this, JaCoCo misses everything the UI tests run.
    extensions.configure<JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}

// The Compose compiler emits public ComposableSingletons$*Kt classes whose hashed lambda getters change with unrelated
// edits. They aren't API, so keep them out of the committed dump.
tasks.withType<kotlinx.validation.KotlinApiBuildTask>().configureEach {
    ignoredClasses.addAll(
        inputClassesDirs.elements.map { dirs ->
            dirs.flatMap { location ->
                val root = location.asFile
                root.walkTopDown()
                    .filter { file -> file.isFile && file.name.startsWith("ComposableSingletons$") }
                    .map { file -> file.relativeTo(root).path.removeSuffix(".class").replace(File.separatorChar, '.') }
                    .toList()
            }
        },
    )
}

tasks.withType<com.github.benmanes.gradle.versions.updates.DependencyUpdatesTask>().configureEach {
    checkForGradleUpdate = true
    rejectVersionIf {
        listOf("-rc", "-beta", "-alpha", "-m1", "-m2", "-m3").any { word ->
            candidate.version.contains(word, ignoreCase = true)
        }
    }
}

tasks.register("printVersion") {
    val projectVersion = version.toString()
    doLast {
        print(projectVersion)
    }
}

// Read Kotlin source with the same parser as the project. This dependency stays out of the library.
val docsParser by configurations.creating

dependencies {
    docsParser("org.jetbrains.kotlin:kotlin-compiler-embeddable:${libs.versions.kotlin.get()}")
}

for (mode in listOf("generate", "check")) {
    tasks.register<JavaExec>("${mode}ComponentDocs") {
        group = "documentation"
        description = "Generate or check the Kotlin API index and screenshot gallery."
        classpath = docsParser
        mainClass.set("tools/ApiDocs.java")
        args(mode)
    }
}

tasks.withType<Jar>().matching { it.name == "sourceReleaseJar" }.configureEach {
    from("docs/api.md") { into("docs") }
}
