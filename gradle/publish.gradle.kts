// Uploads every loader leaf's release jar to Modrinth and CurseForge (mod-publish-plugin), skipping a site that
// already holds it. Applied last by the root build. Root tasks: `publishAllMods`, `collectReleaseJars` (-> build/release).
//
// gradle.properties:
//   publish_name                display name prefix
//   publish_modrinth_project    Modrinth project ID; blank skips Modrinth
//   publish_curseforge_project  CurseForge numeric project id; blank skips CurseForge
//   publish_<loader>_requires   required dependencies, comma separated, both sites; loader = fabric | forge | neoforge
//   publish_<loader>_optional   optional dependencies, likewise
//   publish_skip                project paths left out, comma separated
//   publish_environment         Modrinth environment; default client_and_server
//
// Per-run switches (-P, or ORG_GRADLE_PROJECT_<name> in CI):
//   publish.dryRun=true    builds and logs every upload without making it
//   publish.type=beta      alpha | beta | release; default beta
//   publish.changelog=...  text; else publish.changelogFile (whole file), else the "## <version>" section of
//                          CHANGELOG.md, else commit subjects since the previous v* / *-v<n> tag
//
// Tokens: MODRINTH_TOKEN, CURSEFORGE_TOKEN (upload), CURSEFORGE_API_KEY (Core API read key: the upload token cannot
// list files); or modrinth.token, curseforge.token, curseforge.apiKey in ~/.gradle/gradle.properties.

import groovy.json.JsonSlurper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

buildscript {
    repositories { gradlePluginPortal() }
    dependencies { classpath("me.modmuss50:mod-publish-plugin:2.2.1") }
}

fun setting(name: String): String = (findProperty("publish_$name") as String?)?.trim().orEmpty()
fun list(name: String): List<String> = setting(name).split(',').map(String::trim).filter(String::isNotEmpty)

val modName = setting("name").ifEmpty { error("publish_name missing") }
val modrinthProject = setting("modrinth_project")
val curseforgeProject = setting("curseforge_project")
val dryRunSwitch = providers.gradleProperty("publish.dryRun").map(String::toBoolean).orElse(false)
val curseforgeApiKey = providers.environmentVariable("CURSEFORGE_API_KEY").orElse(providers.gradleProperty("curseforge.apiKey"))

val loaders = setOf("fabric", "forge", "neoforge", "lexforge")
val skipped = list("skip").toSet()
val leaves = subprojects.filter {
    it.name in loaders || (it.parent == rootProject && it.name[0].isDigit() && it.childProjects.isEmpty())
}.filter { it.path !in skipped }

fun javaFor(mc: String): Int {
    val v = mc.split('.').map(String::toInt)
    if (v[0] >= 26) return 25
    val patch = v.getOrElse(2) { 0 }
    return when {
        v[1] < 17 -> 8
        v[1] < 20 || (v[1] == 20 && patch < 5) -> 17
        else -> 21
    }
}

val http: HttpClient = HttpClient.newHttpClient()
val userAgent = "${rootProject.name}-release"

fun httpGet(url: String, headers: Map<String, String> = emptyMap()): HttpResponse<String> {
    val request = HttpRequest.newBuilder(URI(url)).header("User-Agent", userAgent)
    headers.forEach { (k, v) -> request.header(k, v) }
    return http.send(request.build(), HttpResponse.BodyHandlers.ofString())
}

fun json(text: String): Any = JsonSlurper().parseText(text)

val modrinthVersions: Set<String> by lazy {
    val r = httpGet("https://api.modrinth.com/v2/project/$modrinthProject/version")
    check(r.statusCode() == 200) { "Modrinth version list: HTTP ${r.statusCode()} ${r.body().take(300)}" }
    @Suppress("UNCHECKED_CAST")
    (json(r.body()) as List<Map<String, Any?>>).map { it["version_number"] as String }.toSet()
}

// api.curseforge.com edge (CloudFront/WAF) intermittently 403s CI IPs with an empty body; a key failure has a JSON body.
fun curseforgeGet(url: String, key: String): String {
    var last: HttpResponse<String>? = null
    for (attempt in 1..6) {
        val r = httpGet(url, mapOf("x-api-key" to key, "Accept" to "application/json"))
        if (r.statusCode() == 200) return r.body()
        last = r
        logger.warn("CurseForge GET HTTP ${r.statusCode()} (attempt $attempt/6): $url")
        if (attempt < 6) Thread.sleep(attempt * 8000L)
    }
    error("CurseForge GET failed: HTTP ${last!!.statusCode()} body='${last.body().take(300)}' $url")
}

val curseforgeFiles: Set<String> by lazy {
    val key = curseforgeApiKey.orNull ?: error("CURSEFORGE_API_KEY unset: CurseForge duplicate check needs a Core API key")
    val names = mutableSetOf<String>()
    var index = 0
    while (true) {
        @Suppress("UNCHECKED_CAST")
        val page = (json(curseforgeGet(
            "https://api.curseforge.com/v1/mods/$curseforgeProject/files?pageSize=50&index=$index", key))
            as Map<String, Any?>)["data"] as List<Map<String, Any?>>
        page.mapTo(names) { it["fileName"] as String }
        if (page.size < 50) break
        index += 50
        Thread.sleep(1000)
    }
    names
}

// "## 1.2.0", "## v1.2.0", "## [1.2.0] - 2026-12-13" all match.
fun versionSection(text: String, version: String): String {
    val lines = text.lines()
    val start = lines.indexOfFirst {
        it.startsWith("## ") && it.removePrefix("## ").trim().split(' ')[0].trim('[', ']').removePrefix("v") == version
    }
    if (start < 0) return ""
    val end = (start + 1 until lines.size).firstOrNull { lines[it].startsWith("## ") } ?: lines.size
    return lines.subList(start + 1, end).joinToString("\n").trim()
}

val commitSubjects: String by lazy {
    val previous = providers.exec {
        commandLine("git", "describe", "--tags", "--abbrev=0", "--match", "v*", "--match", "*-v[0-9]*", "HEAD^")
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim()
    providers.exec {
        commandLine("git", "log", "--pretty=format:- %s (%h)", if (previous.isEmpty()) "HEAD" else "$previous..HEAD")
    }.standardOutput.asText.get().trim()
}

val releaseJars = leaves.associateWith { p ->
    p.provider {
        listOf("reobfJar", "reobfShadowJar", "remapJar", "shadowJar", "jar")
            .mapNotNull { p.tasks.findByName(it) as AbstractArchiveTask? }
            .first { it.archiveClassifier.get().isEmpty() }
    }.flatMap { it.archiveFile }
}

leaves.forEach { p ->
    val mc = if (p.parent == rootProject) p.name else p.parent!!.name
    val loader = if (p.name in loaders && p.name != "lexforge") p.name else "forge"
    val loaderName = mapOf("fabric" to "Fabric", "forge" to "Forge", "neoforge" to "NeoForge").getValue(loader)
    val jar = releaseJars.getValue(p)
    val siteVersion = p.provider { "${p.version}+mc$mc-$loader" }
    val required = list("${loader}_requires")
    val optionals = list("${loader}_optional")
    val changelogText = providers.gradleProperty("publish.changelog")
        .orElse(providers.gradleProperty("publish.changelogFile").map { rootProject.file(it).readText() })
        .orElse(p.provider {
            rootProject.file("CHANGELOG.md").takeIf(File::isFile)?.let { versionSection(it.readText(), p.version.toString()) }.orEmpty()
        })
        .map { text -> text.trim().ifEmpty { commitSubjects.ifEmpty { "$modName ${p.version}." } } }

    p.apply<me.modmuss50.mpp.MppPlugin>()
    p.configure<me.modmuss50.mpp.ModPublishExtension> {
        file.set(jar)
        version.set(siteVersion)
        displayName.set(p.provider { "$modName ${p.version} for Minecraft $mc $loaderName" })
        changelog.set(changelogText)
        type.set(when (providers.gradleProperty("publish.type").getOrElse("beta").lowercase()) {
            "alpha" -> ALPHA
            "release", "stable" -> STABLE
            else -> BETA
        })
        modLoaders.add(loader)
        dryRun.set(dryRunSwitch)

        if (modrinthProject.isNotEmpty()) modrinth {
            projectId.set(modrinthProject)
            accessToken.set(providers.environmentVariable("MODRINTH_TOKEN").orElse(providers.gradleProperty("modrinth.token")))
            minecraftVersions.add(mc)
            environment.set(me.modmuss50.mpp.platforms.modrinth.ModrinthEnvironment.valueOf(
                setting("environment").ifEmpty { "client_and_server" }.uppercase()))
            if (required.isNotEmpty()) requires(*required.toTypedArray())
            if (optionals.isNotEmpty()) optional(*optionals.toTypedArray())
        }

        if (curseforgeProject.isNotEmpty()) curseforge {
            projectId.set(curseforgeProject)
            accessToken.set(providers.environmentVariable("CURSEFORGE_TOKEN").orElse(providers.gradleProperty("curseforge.token")))
            minecraftVersions.add(mc)
            javaVersions.add(JavaVersion.toVersion(javaFor(mc)))
            client.set(true)
            server.set(true)
            if (required.isNotEmpty()) requires(*required.toTypedArray())
            if (optionals.isNotEmpty()) optional(*optionals.toTypedArray())
        }
    }

    p.tasks.matching { it.name == "publishModrinth" }.configureEach {
        onlyIf("not yet on Modrinth") { siteVersion.get() !in modrinthVersions }
    }
    // Dry run without a read key: no CurseForge duplicate check.
    p.tasks.matching { it.name == "publishCurseforge" }.configureEach {
        onlyIf("not yet on CurseForge") {
            (dryRunSwitch.get() && !curseforgeApiKey.isPresent) || jar.get().asFile.name !in curseforgeFiles
        }
    }
}

tasks.register("publishAllMods") {
    group = "publishing"
    dependsOn(leaves.map { "${it.path}:publishMods" })
}

tasks.register<Sync>("collectReleaseJars") {
    group = "publishing"
    into(layout.buildDirectory.dir("release"))
    leaves.forEach {
        from(releaseJars.getValue(it))
        dependsOn("${it.path}:build")
    }
}
