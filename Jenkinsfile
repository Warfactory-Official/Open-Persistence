@Library('wf-ci') _

def libs = 'versions/1.12.2/build/libs versions/1.20.1/fabric/build/libs versions/1.20.1/forge/build/libs ' +
    'versions/1.21.1/fabric/build/libs versions/1.21.1/neoforge/build/libs ' +
    'versions/26.1/fabric/build/libs versions/26.1/neoforge/build/libs'

wfBuild(
    repo: 'Open-Persistence',
    upstream: ['WfLib/main'],
    await: ['WfLib/main'],
    jdk: '25',
    branches: ['main', 'master'],
    build: '--no-daemon -PmodVersion=1.0.0-SNAPSHOT :1.12.2:build :1.20.1:fabric:build :1.20.1:forge:build ' +
        ':1.21.1:fabric:build :1.21.1:neoforge:build :26.1:fabric:build :26.1:neoforge:build',
    archive: 'versions/**/build/libs/*.jar',
    latest: [
        tag: 'snapshots',
        title: 'Snapshots',
        notes: 'Rolling snapshot build of Open Persistence for Minecraft 1.12.2, 1.20.1, 1.21.1 and 26.1 from commit ${sha}.',
        filesCmd: "find ${libs} -maxdepth 1 -name '*.jar' ! -name '*-dev.jar' ! -name '*-sources.jar' ! -name '*-javadoc.jar' | sort",
        prerelease: true,
    ],
    tagRolling: [
        tag: 'wf', jdk: '25', build: ':1.20.1:forge:build -PmodVersion=1.1.0 --no-daemon',
        stage: '''
src=$(find versions/1.20.1/forge/build/libs -maxdepth 1 -name 'openpersistence-1.20.1-Forge-*.jar' ! -name '*-sources*' ! -name '*-dev*' ! -name '*-slim*' | sort | head -1)
[ -n "$src" ] || { echo "No release jar in versions/1.20.1/forge/build/libs" >&2; exit 1; }
cp "$src" openpersistence.jar
''',
        filesCmd: 'echo openpersistence.jar',
    ],
    modRelease: [
        versionCmd: '''sed -nE 's/^version\\.[^=]+=[[:space:]]*([^[:space:]]+).*/\\1/p' gradle.properties | sort -V | tail -n1''',
        build: '--no-daemon collectReleaseJars',
        publish: '--no-daemon publishAllMods',
        collect: 'mkdir -p dist && cp build/release/*.jar dist/',
        name: 'Open Persistence @VERSION@',
        latest: false,
    ],
)
