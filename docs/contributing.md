# Trying and extending Riso Compose

## Build a consumer against a checkout

Put the app and Riso in sibling directories. Leave the app's normal dependency declaration in place.
Run these commands from the app with JDK 21 and the Android SDK configured.

```sh
./gradlew --include-build ../Riso-Compose :app:dependencyInsight \
  --configuration debugRuntimeClasspath --dependency me.haroldmartin:riso-compose
./gradlew --include-build ../Riso-Compose :app:assembleDebug
```

The report should resolve the coordinate to the included project. Use the appropriate app module and configuration
for your build. Include the flag on each invocation, including tests.

For app CI, store the full reviewed Riso commit SHA in the app repository's `RISO_REVIEWED_SHA` variable.
The following steps go in a read-only job with Java and the Android SDK available. The Riso build runs code from
that revision, so keep publishing and signing credentials out of the job.

```yaml
permissions:
  contents: read
steps:
  - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1
    with:
      path: app
      persist-credentials: false
  - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1
    with:
      repository: hbmartin/Riso-Compose
      ref: ${{ vars.RISO_REVIEWED_SHA }}
      path: Riso-Compose
      persist-credentials: false
  - name: Verify revision and build
    working-directory: app
    env:
      REVIEWED_SHA: ${{ vars.RISO_REVIEWED_SHA }}
    run: |
      test "$(git -C ../Riso-Compose rev-parse HEAD)" = "$REVIEWED_SHA"
      ./gradlew --include-build ../Riso-Compose :app:assembleDebug
      ./gradlew --include-build ../Riso-Compose :app:testDebugUnitTest
```

The existing manual snapshot workflow on `main` is independent of composite builds.

## Start a component

From the library root run `python3 tools/new-component.py RisoBookmark`. It creates the Kotlin source,
a Robolectric test and a screenshot preview. Existing declarations and files are protected.
Implement the behavior, then follow the printed checklist.

1. Add KDoc, including when to choose a related component. Translate library-owned text in all resource folders.
2. Register a working demo in the showcase's `Demo.kt`, exercise it in `ShowcaseTest` and update the README and glossary.
3. Run `./gradlew updateDebugScreenshotTest` and inspect the changed images in both reading directions at both text sizes.
4. Edit the screenshot groups and captions in `tools/components.md.in`. Keep component names in backticks in each
   third-level heading. Run `./gradlew generateComponentDocs` for the gallery and API index. The generator reads
   public Kotlin declarations and KDoc. Check both generated files into the repository.
5. Review the intentional API changes with `./gradlew releaseApiDump`. Include upgrade instructions for breaking changes.

## Verify

```sh
./gradlew assemble testDebugUnitTest lintDebug detektMain releaseApiCheck validateDebugScreenshotTest \
  createDebugUnitTestCoverageReport dokkaGenerate checkComponentDocs sourceReleaseJar
```

Check the packaged copy with
`unzip -p build/intermediates/source_jar/release/release-sources.jar docs/api.md | cmp - docs/api.md`.
Use an e-ink reader when available to check redraws during paging, tab changes and holds. Record Android version,
hardware key mapping, missed or double turns and visible ghosting separately from emulator results.
