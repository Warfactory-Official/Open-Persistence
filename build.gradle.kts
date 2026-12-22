import com.gtnewhorizons.retrofuturagradle.minecraft.RunMinecraftTask
import com.gtnewhorizons.retrofuturagradle.util.Distribution

plugins {
    id("dev.prism")
}

group = "com.norwood"
version = (findProperty("modVersion") as String?) ?: "1.0.0"

// client2 ("Player2", own game dir): second offline UUID => log out on one client, kill the body with the other.
// MDG: Prism runs {} reflectively calls gameDirectory.set(File) on a Directory property => throws; MDG container instead
// (`neoForge`; 1.20.1 `legacyForge`).
fun org.gradle.api.Project.registerSecondClientMdg(extensionName: String) {
    val ext = extensions.findByName(extensionName) ?: return
    ext.withGroovyBuilder {
        "runs" {
            "register"("client2") {
                "client"()
                setProperty("gameDirectory", layout.projectDirectory.dir("run/client2"))
                getProperty("programArguments").withGroovyBuilder { "addAll"("--username", "Player2") }
            }
        }
    }
    // MDG registers prepare<Run>Run as IDE sync trigger for its own runs only => IDE-launched client2 lacks its argfile
    // ("Could not find or load main class @…txt"). Gradle `runClient2` unaffected.
    try {
        val ide = net.neoforged.moddevgradle.internal.IdeIntegration.of(
            this, net.neoforged.moddevgradle.internal.Branding.MDG)
        ide.runTaskOnProjectSync(tasks.named("prepareClient2Run"))
    } catch (e: Throwable) {
        logger.warn("Open Persistence: could not register client2 as an IDE sync task ({}); " +
            "run `gradlew {}:runClient2` from the terminal, or run `prepareClient2Run` before the IDE launch.",
            e.message, path)
    }
}

// Loom: Prism runs {} mis-invokes getRuns => throws; Loom container instead.
fun org.gradle.api.Project.registerSecondClientLoom() {
    val loom = extensions.findByName("loom") ?: return
    loom.withGroovyBuilder {
        "runs" {
            "register"("client2") {
                "client"()
                "configName"("Minecraft Client 2")
                "runDir"("run/client2")
                "programArgs"("--username", "Player2")
            }
        }
    }
}

// RFG: no run container; RunMinecraftTask recomputes its command from own properties at execution => clone `runClient`
// through providers (configurator order). systemProperties / maxHeapSize non-lazy => doFirst.
fun org.gradle.api.Project.registerSecondClientRfg() {
    val src = tasks.named("runClient", RunMinecraftTask::class.java)
    tasks.register("runClient2", RunMinecraftTask::class.java, Distribution.CLIENT, gradle).configure {
        group = "retrofuturagradle"
        description = "Runs a second 1.12.2 client (Player2) alongside runClient for testing bodies"
        dependsOn(src.map { it.dependsOn })
        mainClass.set(src.flatMap { it.mainClass })
        classpath = files(src.map { it.classpath })
        tweakClasses.set(src.flatMap { it.tweakClasses })
        extraArgs.set(src.flatMap { it.extraArgs })
        extraJvmArgs.set(src.flatMap { it.extraJvmArgs })
        cmdlineArgs.set(src.flatMap { it.cmdlineArgs })
        cmdlineJvmArgs.set(src.flatMap { it.cmdlineJvmArgs })
        mcExtExtraRunJvmArguments.set(src.flatMap { it.mcExtExtraRunJvmArguments })
        lwjglVersion.set(src.flatMap { it.lwjglVersion })
        assetsDirectory.set(src.flatMap { it.assetsDirectory })
        mcVersion.set(src.flatMap { it.mcVersion })
        userUUID.set(src.flatMap { it.userUUID })
        accessToken.set(src.flatMap { it.accessToken })
        username.set("Player2")
        setWorkingDir(layout.projectDirectory.dir("run/client2").asFile)
        doFirst {
            val s = src.get()
            s.systemProperties.forEach { (k, v) -> systemProperty(k, v) }
            s.maxHeapSize?.let { setMaxHeapSize(it) }
        }
    }
}

// Dev server: online-mode=false (unauthenticated dev clients => "Invalid session") + eula. Run dirs regenerated => doFirst;
// other keys kept.
fun org.gradle.api.Project.configureOfflineServer() {
    tasks.matching { it.name == "runServer" }.configureEach {
        val serverTask = this as org.gradle.api.tasks.JavaExec
        doFirst {
            // Game dir: Loom/MDG (Prism) = <root>/runs/<version>/<loader>/server via --gameDir; RFG = working dir. Wrong dir => ignored.
            val workingDir = serverTask.workingDir
            val gameDir = if (workingDir.name == "run") {
                workingDir
            } else {
                java.io.File(workingDir, "runs/${project.parent?.name}/${project.name}/server")
            }
            gameDir.mkdirs()
            java.io.File(gameDir, "eula.txt").writeText("eula=true\n")
            val props = java.io.File(gameDir, "server.properties")
            val settings = linkedMapOf<String, String>()
            if (props.exists()) {
                props.readLines().forEach { line ->
                    val trimmed = line.trim()
                    val eq = trimmed.indexOf('=')
                    if (eq > 0 && !trimmed.startsWith("#")) {
                        settings[trimmed.substring(0, eq)] = trimmed.substring(eq + 1)
                    }
                }
            }
            settings["online-mode"] = "false"
            props.writeText(settings.entries.joinToString("\n") { "${it.key}=${it.value}" } + "\n")
            serverTask.logger.lifecycle("Open Persistence: dev server forced to offline mode (online-mode=false) in {}", gameDir)
        }
    }
}


fun org.gradle.api.Project.withCore() {
    extensions.getByType(SourceSetContainer::class.java).named("main") {
        java.srcDir(rootProject.file("core/src/main/java"))
    }
}

run {
    val root = rootProject
    val globalOverride = root.findProperty("modVersion") as String?
    gradle.projectsEvaluated {
        root.subprojects.forEach { sub ->
            val mc = if (sub.parent == root) sub.name else sub.parent?.name
            val resolved = globalOverride ?: (mc?.let { root.findProperty("version.$it") as String? })
            if (resolved != null) {
                sub.version = resolved
                sub.tasks.withType(AbstractArchiveTask::class.java).configureEach {
                    archiveVersion.set(resolved)
                }
            }
        }
    }
}

prism {
    metadata {
        modId = "openpersistence"
        name = "Open Persistence"
        description = "Open source reimplementation of Persistent Players, with fixes and mod compatibility."
        license = "LGPL-3.0-only"
        author("MrNorwood")
    }

    modrinthMaven()
    maven("BlameJared", "https://maven.blamejared.com")
    // henkelmax: corelib. GraveStone CurseForge-only => CurseMaven.
    maven("henkelmax", "https://maven.maxhenkel.de/repository/public")
    maven("CurseMaven", "https://www.cursemaven.com")

    version("1.21.1") {
        rawCommonProject { withCore() }
        fabric {
            loaderVersion = "0.18.6"
            fabricApi("0.116.9+1.21.1")
            rawProject { registerSecondClientLoom(); configureOfflineServer() }
        }
        neoforge {
            loaderVersion = "21.1.222"
            dependencies {
                modCompileOnly("maven.modrinth:curios:9.5.1+1.21.1")
                // Corpse, GraveStone each shade own corelib => no corelib dep.
                modCompileOnly("maven.modrinth:corpse:neoforge-1.21.1-1.1.13")
                modCompileOnly("curse.maven:gravestone-mod-238551:8056307")

                // Dev runs only, one grave mod at a time.
                modRuntimeOnly("maven.modrinth:corpse:neoforge-1.21.1-1.1.13")
                // modRuntimeOnly("curse.maven:gravestone-mod-238551:8056307")
            }
            rawProject {
                registerSecondClientMdg("neoForge"); configureOfflineServer()
                // mavenLocal first: local wflib build wins.
                repositories {
                    mavenLocal { content { includeGroup("com.wf.wflib") } }
                    maven("https://repo.warfactory.co/snapshots") { content { includeGroup("com.wf.wflib") } }
                }
                dependencies {
                    "compileOnly"("com.wf.wflib:wflib-neoforge-1.21.1:1.8.50-SNAPSHOT") { isTransitive = false }
                }
            }
        }
    }

    version("1.20.1") {
        rawCommonProject { withCore() }
        fabric {
            loaderVersion = "0.18.6"
            fabricApi("0.92.7+1.20.1")
            rawProject { registerSecondClientLoom(); configureOfflineServer() }
        }
        forge {
            loaderVersion = "47.4.18"
            dependencies {
                modCompileOnly("maven.modrinth:curios:5.14.1+1.20.1")
                // Corpse, GraveStone each shade own corelib => no corelib dep.
                modCompileOnly("maven.modrinth:corpse:forge-1.20.1-1.0.23")
                modCompileOnly("curse.maven:gravestone-mod-238551:7099725")

                // Dev runs only, one grave mod at a time.
                modRuntimeOnly("maven.modrinth:corpse:forge-1.20.1-1.0.23")
                // modRuntimeOnly("curse.maven:gravestone-mod-238551:7099725")
            }
            rawProject { registerSecondClientMdg("legacyForge"); configureOfflineServer() }
        }
    }

    version("1.12.2") {
        legacyForge {
            mcVersion = "1.12.2"
            forgeVersion = "14.23.5.2847"
            mappingChannel = "stable"
            mappingVersion = "39"
            accessTransformer("src/main/resources/META-INF/openpersistence_at.cfg")
            // No mixins; auto-wired MixinBooter processor fails to find ASM.
            mixinBooter = false

            // Prism accessTransformer(): dev workspace only, no FMLAT manifest entry => wired here for the reobf jar.
            rawProject {
                tasks.withType(org.gradle.api.tasks.bundling.Jar::class.java).configureEach {
                    manifest.attributes(mapOf("FMLAT" to "openpersistence_at.cfg"))
                }
            }

            rawProject { registerSecondClientRfg(); configureOfflineServer() }

            dependencies {
                // ModularWarfare, Shining fork.
                localJar("libs/modularwarfare-shining.jar")
            }
        }
    }

    version("26.1") {
        rawCommonProject { withCore() }
        fabric {
            loaderVersion = "0.18.6"
            fabricApi("0.145.2+26.1.1")
            rawProject { registerSecondClientLoom(); configureOfflineServer() }
        }
        neoforge {
            loaderVersion = "26.1.1.0-beta"
            dependencies {
                modCompileOnly("maven.modrinth:curios:15.0.0-beta.1+26.1")
                // Corpse, GraveStone each shade own corelib => no corelib dep.
                modCompileOnly("maven.modrinth:corpse:neoforge-1.1.16+26.1.2")
                modCompileOnly("curse.maven:gravestone-mod-238551:8056350")

                // Dev runs only, one grave mod at a time.
                modRuntimeOnly("maven.modrinth:corpse:neoforge-1.1.16+26.1.2")
                // modRuntimeOnly("curse.maven:gravestone-mod-238551:8056350")
            }
            rawProject { registerSecondClientMdg("neoForge"); configureOfflineServer() }
        }
    }

    version("26.2") {
        rawCommonProject { withCore() }
        fabric {
            loaderVersion = "0.18.6"
            fabricApi("0.161.2+26.2")
            rawProject { registerSecondClientLoom(); configureOfflineServer() }
        }
        neoforge {
            loaderVersion = "26.2.0.95"
            dependencies {
                modCompileOnly("maven.modrinth:curios:16.0.0+26.2")
                modCompileOnly("maven.modrinth:corpse:neoforge-1.1.22+26.2")
                modCompileOnly("maven.modrinth:gravestone-mod:neoforge-1.0.40+26.2")
                modRuntimeOnly("maven.modrinth:corpse:neoforge-1.1.22+26.2")
            }
            rawProject { registerSecondClientMdg("neoForge"); configureOfflineServer() }
        }
    }

    version("26.3") {
        rawCommonProject { withCore() }
        fabric {
            loaderVersion = "0.20.1"
            fabricApi("0.169.4+26.3")
            rawProject { registerSecondClientLoom(); configureOfflineServer() }
        }
        neoforge {
            loaderVersion = "26.3.0.119"
            dependencies {
                modCompileOnly("maven.modrinth:curios:17.0.2+26.3")
                modCompileOnly("maven.modrinth:corpse:neoforge-1.1.22+26.3")
                modCompileOnly("maven.modrinth:gravestone-mod:neoforge-1.0.41+26.3")
                modRuntimeOnly("maven.modrinth:corpse:neoforge-1.1.22+26.3")
            }
            rawProject { registerSecondClientMdg("neoForge"); configureOfflineServer() }
        }
    }

}

apply(from = "gradle/publish.gradle.kts")
