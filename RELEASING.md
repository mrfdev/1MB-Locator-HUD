# Publishing a release

Public release artifacts are built, tested, attested, and uploaded by [the release workflow](.github/workflows/release.yml). Do not manually replace a published JAR: its SHA-256 digest and Sigstore provenance identify the exact workflow artifact.

## Prepare the release commit

1. Run and test the intended development JAR locally.
2. Promote the version consistently in `gradle.properties`, `README.md`, `CHANGELOG.md`, and `ROADMAP.md`. Remove or advance the README and roadmap development-version entries so they no longer identify the released version as in development.
3. Change the matching changelog heading from `in development` to the release name, for example `Snapshot Public Beta 5`.
4. Make the README identify that version as **Current release** and make the roadmap identify it as the current public release.
5. Run `./gradlew clean build`, both production-client smoke tests, and the JAR checks documented in the README.
6. Commit and push the release commit on `main`.
7. Create and push `v<version>` at that exact commit. Never move a published release tag.

The workflow rejects a tag that does not match `mod_version`, does not point at its checked-out commit, is not on `main`, still has an in-development changelog heading or development-version label, or disagrees with the README or roadmap. It revalidates the remote tag immediately before attestation and again before publication.

## Run the workflow from the tag

Prepare the Markdown release body in a local file, excluding checksum and attestation instructions—the workflow appends those from the artifact it actually builds. Then dispatch the workflow from the pushed tag:

```sh
VERSION="$(sed -n 's/^mod_version=//p' gradle.properties)"
gh workflow run release.yml \
  --repo mrfdev/1MB-Locator-HUD \
  --ref "v${VERSION}" \
  --field prerelease=true \
  --field notes=@/absolute/path/to/release-notes.md
```

Running from the tag is required. It binds the GitHub OIDC identity and Sigstore provenance to the same tag and commit used for the build.

The workflow performs the strict clean build, verifies the generated checksum, runs the production client both with and without optional Mod Menu, downloads and reverifies the exact runtime files, and creates and locally verifies GitHub/Sigstore provenance for the runtime JAR. It then creates a draft release, downloads and byte-compares both draft assets, and publishes only that verified draft. The release receives the runtime JAR and its `.sha256` file; the source remains available from the tagged repository.

If upload, draft verification, or final publication fails, inspect the repository's draft releases before retrying. Confirm whether the leftover draft is incomplete or already verified, then either publish that exact verified draft or delete only that draft before rerunning; the workflow refuses to replace either a draft or published release that already exists for the tag.

## Verify a published JAR

The release notes contain a version-specific command that also pins the source commit. The general form is:

```sh
gh attestation verify 1MB-Locator-HUD-<version>.jar \
  --repo mrfdev/1MB-Locator-HUD \
  --signer-workflow mrfdev/1MB-Locator-HUD/.github/workflows/release.yml \
  --source-ref refs/tags/v<version> \
  --source-digest <commit-sha-from-the-release-notes> \
  --deny-self-hosted-runners
```

This verifies artifact integrity and provenance: repository, signer workflow, release tag and commit, GitHub-hosted runner, and Sigstore signature. It does not claim that the code is bug-free or replace source review and testing.
