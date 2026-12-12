# Contributing to commandline-ktx

Thanks for helping improve the Kotlin parser. Bug reports, documentation fixes, tests, and focused features are welcome. Please follow the [Code of Conduct](CODE_OF_CONDUCT.md).

## Branch and pull request flow

`main` is the default integration branch. Everyone uses the same short-lived topic-branch flow; there is no separate `develop` branch.

1. Start from the latest `main`. Fork the repository if you do not have write access; maintainers can create a branch in this repository.
2. Create a descriptive branch such as `fix/negative-values`, `feat/help-output`, or `docs/contributing`. A personal prefix is fine; branch names are not an eligibility rule.
3. Make one focused change. Add or update tests for parser behavior and update the README or KDoc when public behavior changes.
4. Run `./gradlew spotlessCheck build` locally. To apply the existing Spotless formatting first, run `./scripts/prepare_for_pr.sh -y`, inspect its diff, then rerun the checks.
5. Open a pull request **into `main`** using the template. Include the reason for the change, the behavior you tested, and any API or release impact. Draft pull requests are welcome for early feedback.
6. The verification workflow runs on the pull request. A maintainer reviews it, resolves feedback, and merges it when checks and branch rules are satisfied. Prefer a squash merge so each PR becomes one clear change on `main`.

External contributors can keep a fork current with `git fetch upstream` and branch from `upstream/main`. Maintainers should also branch from current `main` and use a pull request, including for their own changes. Delete a topic branch after its pull request is merged.

## Local development

The Gradle wrapper supplies Gradle 8.14, and the modules use a Java 17 toolchain. The `library` and `mcp-bridge` modules provide the published parser and optional adapter. The `demo` module contains runnable examples and `benchmarks` holds opt-in JMH performance tests.

```bash
./gradlew spotlessCheck build
./gradlew :library:test
./gradlew :demo:run --args='--help'
```

`./scripts/prepare_for_pr.sh --check -y` checks Spotless without editing files. Its default mode applies formatting. Keep generated files, local credentials, and unrelated worktree changes out of the pull request.

The build checks both published JVM APIs against versioned signature files. Review differences before updating the baselines. See [benchmarks and compatibility checks](benchmarks/README.md) for commands and tradeoffs.

For architecture and known limitations, see [Project map](docs/PROJECT_MAP.md). Keep CLI parsing, structured input, and schema export aligned when changing input behavior.

## Releases

Only maintainers publish. Contributors can note release impact in a pull request; they need no publishing credentials. Merging a pull request never publishes a package.

Release when the intended changes are merged and documented, and `verify` passes on `main`. Use a patch version for compatible fixes, minor for compatible additions, and major for breaking API changes.

1. In a pull request, set both `library/build.gradle.kts` and `mcp-bridge/build.gradle.kts` to the same `X.Y.Z` without `-SNAPSHOT` and update the README dependency examples. For a major release, add migration notes at `docs/releases/vX.Y.Z.md`; the workflow prepends them to generated release notes. Merge after `verify` passes.
2. From a clean checkout of that merged `main` commit, create and push its tag:

   ```bash
   git fetch origin
   git switch main
   git pull --ff-only origin main
   git tag -a vX.Y.Z -m "Release X.Y.Z"
   git push origin vX.Y.Z
   ```

3. Pushing the tag starts `release.yml` immediately. It verifies the tagged commit is on `main`, checks both module versions and the build, then publishes the core and MCP bridge artifacts to Maven Central in one Gradle invocation. After both artifacts are available, the workflow creates a GitHub Release with notes from merged pull requests. Confirm the workflow succeeds; then use another pull request to move both modules to the next `-SNAPSHOT` version.

If Maven publication succeeded and only the GitHub release job failed, check the original run and the public files first. Run `gh workflow run release.yml --ref main -f published_tag=vX.Y.Z` to finish that existing tag. The manual run verifies the tagged build and checks both public POMs and JARs. It skips Maven publication. Never retag or republish an existing Maven version.

Conventional Commit messages are welcome (`feat:`, `fix:`, `docs:`, `test:`), but the pull request title and description matter more than a particular commit format.
