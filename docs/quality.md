# Quality and supply chain

## Checks on every pull request

Pull requests to `main` run the build, the test suites, Android Lint and the public API check.
The iOS workflow also inspects release binaries, to make sure a framework from an unused module
is not linked (`scripts/check-ios-linkage.sh`). CodeQL runs on pushes to `main` and weekly.

## Public API

All 14 Kotlin modules use explicit-API mode and commit an ABI dump. A change to the public surface
fails `checkKotlinAbi` until the dump is regenerated and reviewed.

## Software bill of materials

The published Kotlin modules are set up to produce a [CycloneDX](https://cyclonedx.org/) SBOM:

```bash
./gradlew cyclonedxBom   # <module>/build/reports/bom.json
```

## Shrinking

`grant-core` needs no ProGuard or R8 rules. The demo app is built with minification in CI.

## Baseline Profile

None is shipped: the permission request path is started by the user and waits on a system dialog,
so ahead-of-time compilation has nothing measurable to improve.
