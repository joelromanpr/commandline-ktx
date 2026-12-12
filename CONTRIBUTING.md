# Contributing to commandline-ktx

Bug reports, documentation, tests and focused features are welcome. Please follow the [Code of Conduct](CODE_OF_CONDUCT.md).

## Make a change

1. Start a short-lived branch from current `main`. Use a fork if you lack write access. Maintainers follow the same pull request flow.
2. Keep the change focused. Test observable results and error cases. Update the README or KDoc for public behavior changes.
3. Run the checks below with JDK 17. The wrapper supplies Gradle 8.14.
4. Open a pull request to `main` using the template. Explain why, what you verified and any API or release impact. Leave generated files, credentials and unrelated edits out of the PR.
5. A maintainer reviews the change and resolves feedback. Once `verify` and branch rules pass, prefer a squash merge. Delete the merged topic branch.

## Check your work

```sh
./gradlew spotlessCheck build
```

| For a faster iteration | Run |
| --- | --- |
| Parser tests | `./gradlew :library:test` |
| Tool and demo tests | `./gradlew :mcp-bridge:test :demo:test` |
| Demo help | `./gradlew -q :demo:run --args='--help'` |
| Check formatting | `./scripts/prepare_for_pr.sh --check -y` |
| Apply formatting and review the diff | `./scripts/prepare_for_pr.sh -y` then `git diff` |

Keep CLI parsing, typed maps, JSON Schema and the bridge consistent. The build checks public JVM signatures in both published modules. Review intentional changes before updating baselines.

[Source map](docs/PROJECT_MAP.md#source-map) · [Demo](demo/README.md) · [Benchmarks and API checks](benchmarks/README.md)

## Releases

Only maintainers publish. A merge alone never publishes. Choose a patch for compatible fixes, a minor for compatible additions and a major for breaking changes.

1. Open a release PR. Set both `library/build.gradle.kts` and `mcp-bridge/build.gradle.kts` to the same `X.Y.Z`. Update dependency examples in the [README](README.md), [bridge](mcp-bridge/README.md) and [agent skill](skills/commandline-ktx/SKILL.md). Update `DEMO_VERSION`. Put release notes in `docs/releases/vX.Y.Z.md`, including migration steps for major releases.
2. Merge after verification. Wait for `verify` on the merged `main` commit. From a clean checkout, confirm the commit and push its annotated tag.

   ```sh
   git fetch origin
   git switch main
   git pull --ff-only origin main
   git status --short
   git rev-parse HEAD
   git tag -a vX.Y.Z -m "Release X.Y.Z"
   git push origin vX.Y.Z
   ```

3. Follow [Publish release](.github/workflows/release.yml). It checks ancestry, versions and the build, publishes both artifacts together, verifies their POMs and JARs on Maven Central and creates a GitHub release. After success, open another PR for both modules’ next `-SNAPSHOT` version. Keep installation examples on the public version.

### Recover a GitHub release

If Maven publication succeeded and only the GitHub release job failed, confirm the original job and all four public files. Then run the following for the existing tag. It verifies the tagged build and artifacts and skips Maven publication.

```sh
gh workflow run release.yml --ref main -f published_tag=vX.Y.Z
```

Never retag or republish an existing Maven version.
