// SPDX-License-Identifier: Apache-2.0
// Copyright Diametrical Ltd.
//
// `fuaran-core` — the C-ABI JNI binding under the Kotlin surface: the hand-written JNI
// shim over the fuaran-rs `fuaran_*` session surface, plus the native packaging (a
// desktop `.dll`/`.so`/`.dylib` for tests; Android per-ABI `.so`s in `jniLibs/` via
// cargo-ndk). Depends on `fuaran-ui` for the render-projection decoder the round-trip
// test re-projects into. (Phase 543; wired into the Gradle graph at Phase 545.)
import java.io.File

import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinJvm
import com.vanniktech.maven.publish.SourcesJar

plugins {
    kotlin("jvm")
    id("com.vanniktech.maven.publish")
}

kotlin {
    jvmToolchain(21)
    // Phase 2301 — the ONE corpus locator (`SessionTest` resolves the corpus through it).
    sourceSets.named("test") { kotlin.srcDir(rootProject.file("test-support/kotlin")) }
}

dependencies {
    implementation(project(":fuaran-ui"))
    testImplementation(kotlin("test"))
    testImplementation(project(":fuaran-ui"))
    // The live-session interaction round-trip drives the same server-driven driver over the real core.
    testImplementation(project(":fuaran-driver"))
    testImplementation("junit:junit:4.13.2")
}

// The live-session interaction round-trip (`InteractionRoundTripTest`) needs the desktop native shim
// (`fuaran_jni.dll` + its `fuaran_rs.dll` dependency), built by `dev-scripts/build-native-desktop.ps1`.
// Its absolute path is supplied via `-Pfuaran.lib=<abs>` (or the `FUARAN_LIB` env var); the test
// **cleanly skips** (JUnit `assumeTrue`) when it is unset, so `:fuaran-core:test` stays green on a box
// without the Rust toolchain. When set, we forward it as a system property and put the shim's directory
// on both `java.library.path` and `PATH` so the dependent `fuaran_rs.dll` resolves at load.
tasks.test {
    val libProp = providers.gradleProperty("fuaran.lib").orElse(providers.environmentVariable("FUARAN_LIB"))
    if (libProp.isPresent) {
        val lib = libProp.get()
        systemProperty("fuaran.lib", lib)
        val dir = File(lib).parent
        if (dir != null) {
            systemProperty("java.library.path", dir)
            environment("PATH", dir + File.pathSeparator + (System.getenv("PATH") ?: ""))
        }
    }
    // Phase 1703. The clean skip above is right for a box with no Rust toolchain and is also how a
    // suite comes to report green having certified nothing — so a caller that HAS built the shim
    // says so, and an absent `fuaran.lib` then FAILS instead of skipping. Forwarded explicitly, the
    // way `fuaran.lib` is, rather than trusting the test JVM to inherit an ambient variable: the
    // corpus gate next door spent a long time green precisely because it did trust that.
    val requireNative =
        providers.gradleProperty("fuaran.requireNative")
            .orElse(providers.environmentVariable("FUARAN_REQUIRE_NATIVE"))
    if (requireNative.isPresent) {
        systemProperty("fuaran.requireNative", requireNative.get())
    }
    // The corpus, forwarded explicitly for the reason `fuaran.requireNative` is above.
    System.getenv("FUARAN_WIRE_FIXTURES")?.let { environment("FUARAN_WIRE_FIXTURES", it) }
    System.getProperty("fuaran.corpus")?.let { systemProperty("fuaran.corpus", it) }
    // The driver-semantics scenarios (Phase 2131), likewise.
    System.getenv("FUARAN_PROGRAM_SPEC")?.let { environment("FUARAN_PROGRAM_SPEC", it) }
    testLogging {
        showStandardStreams = true
        events("passed", "skipped", "failed")
    }
}

// Bundled desktop natives (the sqlite-jdbc pattern). The release workflow builds `fuaran_rs` and the
// JNI shim on each desktop platform and stages them under `natives/<platform>/`; this packs them into
// the JAR at `fuaran/core/natives/<platform>/`, where `NativeBridge.loadBundled()` finds them. The
// directory does not exist on a dev box, so a locally built JAR carries none — the desktop test leg
// loads the shim by absolute path instead, exactly as before.
tasks.processResources {
    from(layout.projectDirectory.dir("natives")) {
        into("fuaran/core/natives")
    }
}

// Maven Central — the artifact shape only; identity, licence and SCM are configured once in the
// root build. An empty javadoc jar satisfies Central's javadoc requirement (no Dokka here).
mavenPublishing {
    configure(KotlinJvm(javadocJar = JavadocJar.Empty(), sourcesJar = SourcesJar.Sources()))
}
