import java.io.File
import java.io.ByteArrayOutputStream

plugins {
    java

    id("net.fabricmc.fabric-loom") version "1.19-SNAPSHOT"

    id("com.modrinth.minotaur") version "2.4.+"
    id("me.hypherionmc.cursegradle") version "2.0.+"
    id("com.github.breadmoirai.github-release") version "2.4.+"
    id("io.github.p03w.machete") version "1.+"
    `maven-publish`
}

group = "dev.isxander"
version = "1.2.0+26.4"

repositories {
    mavenCentral()
}

val minecraftVersion: String by project

dependencies {
    val fabricLoaderVersion: String by project

    minecraft("com.mojang:minecraft:$minecraftVersion")

    implementation("net.fabricmc:fabric-loader:$fabricLoaderVersion")
}

java {
    withSourcesJar()
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

fabricApi {
    configureTests {
        createSourceSet = true
        modId = "mixin-conflict-helper-test"
        enableGameTests = false
        enableClientGameTests = true
        eula = true
    }
}

dependencies {
    "gametestImplementation"("net.fabricmc.fabric-api:fabric-api:0.169.4+26.4")
}

// Two separate mod containers are needed to check attribution of both mixins.
val conflict = sourceSets.create("conflict") {
    compileClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += compileClasspath
}
val conflictJars = listOf("overwriter", "injector").map { culprit ->
    tasks.register<Jar>("${culprit}FixtureJar") {
        archiveFileName.set("$culprit.jar")
        destinationDirectory.set(layout.buildDirectory.dir("conflict-fixtures"))
        from(conflict.output) { include("**/${culprit}/**") }
        from("src/conflict/resources/$culprit")
    }
}
loom {
    runs {
        listOf("conflictClient", "conflictClientOptOut").forEach { runName -> create(runName) {
            client()
            runDir("build/run/$runName")
            vmArg("-Djava.awt.headless=true")
            if (runName == "conflictClientOptOut") vmArg("-Dmixinconflicthelper.disablePopup=true")
            vmArg("-Dfabric.noGui=true")
            vmArg("-Dfabric.addMods=" + conflictJars.joinToString(File.pathSeparator) {
                it.get().archiveFile.get().asFile.absolutePath
            })
        } }
    }
}

// A crash is expected. Only the helper's own two-mod diagnosis satisfies this test.
listOf("runConflictClient", "runConflictClientOptOut").forEach { taskName -> tasks.named<JavaExec>(taskName) {
    dependsOn(conflictJars)
    // Inherited by the child JVM, to exercise its headless fallback without a window.
    environment("JAVA_TOOL_OPTIONS", "-Djava.awt.headless=true")
    val output = ByteArrayOutputStream()
    standardOutput = output
    errorOutput = output
    isIgnoreExitValue = true
    doLast {
        val log = output.toString("UTF-8")
        println(log)
        check(executionResult.get().exitValue != 0) { "The deliberate conflict did not crash" }
        check(log.contains("(Mixin Conflict Helper) Injector Fixture tried to inject into code already modified by Overwriter Fixture")) {
            "The helper did not identify both culprit mods"
        }
        check(log.contains("MixinConflictException: Injector Fixture tried to inject into code already modified by Overwriter Fixture")) {
            "The conflict exception did not preserve the diagnosis"
        }
        val launched = log.contains("Mixin Conflict Helper: launched Swing child JVM")
        if (taskName == "runConflictClient") {
            check(launched) { "The headless game JVM skipped the Swing fork" }
            check(log.contains("Mixin Conflict Helper: child display is headless")) { "Missing child headless result" }
        } else {
            check(!launched) { "The explicit popup opt-out still launched a child" }
        }
        println("Conflict attribution assertions passed")
        println("Swing fork and fallback assertions passed for $taskName")
    }
} }

val popupTest = sourceSets.create("popupTest") {
    compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().output + sourceSets.main.get().runtimeClasspath
}
tasks.register<JavaExec>("testConflictPopup") {
    dependsOn(tasks.named(popupTest.classesTaskName))
    classpath = popupTest.runtimeClasspath
    mainClass.set("dev.isxander.mixinconflicthelper.test.PopupTest")
    args(layout.buildDirectory.file("reports/conflict-popup.png").get().asFile.absolutePath)
}

tasks {
    processResources {
        val modId: String by project
        val modName: String by project
        val modDescription: String by project
        val githubProject: String by project

        inputs.property("id", modId)
        inputs.property("group", project.group)
        inputs.property("name", modName)
        inputs.property("description", modDescription)
        inputs.property("version", project.version)
        inputs.property("github", githubProject)

        filesMatching(listOf("fabric.mod.json", "quilt.mod.json")) {
            expand(
                "id" to modId,
                "group" to project.group,
                "name" to modName,
                "description" to modDescription,
                "version" to project.version,
                "github" to githubProject,
            )
        }
    }

    register("releaseMod") {
        group = "mod"

        dependsOn("modrinth")
        dependsOn("modrinthSyncBody")
        dependsOn("curseforge")
        dependsOn("publish")
        dependsOn("githubRelease")
    }
}

val changelogText = file("changelogs/${project.version}.md").takeIf { it.exists() }?.readText() ?: "No changelog provided"

val modrinthId: String by project
if (modrinthId.isNotEmpty()) {
    modrinth {
        token.set(findProperty("modrinth.token")?.toString())
        projectId.set(modrinthId)
        versionNumber.set("${project.version}")
        versionType.set("release")
        uploadFile.set(tasks["jar"])
        gameVersions.set(listOf(minecraftVersion))
        loaders.set(listOf("fabric"))
        changelog.set(changelogText)
        syncBodyFrom.set(file("README.md").readText())
    }
}

val curseforgeId: String by project
if (hasProperty("curseforge.token") && curseforgeId.isNotEmpty()) {
    curseforge {
        apiKey = findProperty("curseforge.token")
        project(closureOf<me.hypherionmc.cursegradle.CurseProject> {
            mainArtifact(tasks["jar"], closureOf<me.hypherionmc.cursegradle.CurseArtifact> {
                displayName = "${project.version}"
            })

            id = curseforgeId
            releaseType = "release"
            addGameVersion(minecraftVersion)
            addGameVersion("Fabric")

            addGameVersion("Java 25")

            changelog = changelogText
            changelogType = "markdown"
        })

        options(closureOf<me.hypherionmc.cursegradle.Options> {
            forgeGradleIntegration = false
        })
    }
}

githubRelease {
    token(findProperty("github.token")?.toString())

    val githubProject: String by project
    val split = githubProject.split("/")
    owner(split[0])
    repo(split[1])
    tagName("${project.version}")
    targetCommitish("1.19")
    body(changelogText)
    releaseAssets(tasks["jar"].outputs.files)
}

publishing {
    publications {
        create<MavenPublication>("mod") {
            groupId = "dev.isxander"
            artifactId = "mixin-conflict-helper"

            from(components["java"])
        }
    }

    repositories {
        if (hasProperty("xander-repo.username") && hasProperty("xander-repo.password")) {
            maven(url = "https://maven.isxander.dev/releases") {
                credentials {
                    username = property("xander-repo.username")?.toString()
                    password = property("xander-repo.password")?.toString()
                }
            }
        } else {
            println("Xander Maven credentials not satisfied.")
        }
    }
}
