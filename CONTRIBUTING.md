# Contributing to Grant 🎯

Thank you for your interest in contributing to Grant! We welcome contributions from the community.

## 🚀 Getting Started

### Prerequisites

- **Kotlin**: Version 2.4.21 (pinned in `gradle/libs.versions.toml` — the Gradle wrapper brings its
  own, you don't need it installed separately)
- **Android Studio**: Latest stable version (for Android development)
- **Xcode**: Latest stable version (for iOS development; required for the iOS test targets and
  `checkKotlinAbi`'s klib dumps)
- **JDK**: Version 17 or higher

### Setup Development Environment

1. **Clone the repository**
   ```bash
   git clone https://github.com/brewkits/Grant.git
   cd Grant
   ```

2. **Open in Android Studio**
   - Open the project in Android Studio
   - Let Gradle sync complete
   - Wait for indexing to finish

3. **Run tests**
   ```bash
   ./gradlew allTests          # Android JVM + iOS simulator, per module
   ./gradlew :grant-core:build # a single module, faster while iterating
   ```

### Looking for a first contribution?

Issues labeled [`good first issue`](https://github.com/brewkits/Grant/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22)
are scoped to be self-contained and don't require deep familiarity with the whole codebase. If
none are open, [`help wanted`](https://github.com/brewkits/Grant/issues?q=is%3Aissue+is%3Aopen+label%3A%22help+wanted%22)
issues are the next best place to look — comment on the issue before starting so effort isn't
duplicated.

## 📝 How to Contribute

### Reporting Bugs

Before creating a bug report, please:
- Check the [existing issues](https://github.com/brewkits/Grant/issues) to avoid duplicates
- Verify the issue on the latest version
- Include as much detail as possible

**Bug Report Template:**
```markdown
**Description**
A clear description of the bug

**To Reproduce**
Steps to reproduce the behavior:
1. ...
2. ...

**Expected Behavior**
What you expected to happen

**Actual Behavior**
What actually happened

**Environment**
- Grant version:
- Platform: Android/iOS
- OS version:
- Device:

**Additional Context**
Any other relevant information
```

### Suggesting Features

Feature suggestions are welcome! Please:
- Check if the feature already exists
- Provide a clear use case
- Explain why it would be useful to most users

### Pull Requests

1. **Fork the repository**

2. **Create a feature branch**
   ```bash
   git checkout -b feature/your-feature-name
   ```

3. **Make your changes**
   - Follow the existing code style
   - Add tests for new functionality
   - Update documentation as needed

4. **Run tests**
   ```bash
   ./gradlew test
   ./gradlew check
   ```

5. **Commit your changes**
   ```bash
   git commit -m "feat: Add your feature description"
   ```

   Follow [Conventional Commits](https://www.conventionalcommits.org/):
   - `feat:` - New feature
   - `fix:` - Bug fix
   - `docs:` - Documentation changes
   - `test:` - Adding or updating tests
   - `refactor:` - Code refactoring
   - `chore:` - Maintenance tasks

6. **Push to your fork**
   ```bash
   git push origin feature/your-feature-name
   ```

7. **Create a Pull Request**
   - Use a clear, descriptive title
   - Reference any related issues
   - Describe your changes in detail

## 💻 Code Guidelines

### Kotlin Style

- Follow [Kotlin Coding Conventions](https://kotlinlang.org/docs/coding-conventions.html)
- Use meaningful variable and function names
- Keep functions small and focused
- Add KDoc comments for public APIs

### Testing

- Write unit tests for all new functionality
- Maintain or improve code coverage
- Use descriptive test names
- Test edge cases and error conditions

### Documentation

- Update README.md if adding new features
- Add KDoc comments for public APIs
- Update relevant documentation in `docs/` folder
- Preview the site with `cd website && npm ci && npm run docs:dev`
- Include code examples where appropriate

## 🏗️ Project Structure

```
Grant/
├── grant-core/          # Core permission management
├── grant-compose/       # Compose UI integration
├── grant-*/             # Opt-in permission, testing, DI and desktop modules
├── website/             # Documentation site (VitePress)
├── demo/                # Demo application
├── docs/                # Documentation
└── README.md            # Main documentation
```

## 🔍 Code Review Process

1. All submissions require review
2. Maintainers will review your PR
3. Address feedback promptly
4. Once approved, maintainers will merge

## 🧭 Project Rules

### iOS framework isolation

`PlatformGrantDelegate` and `PlatformServiceDelegate` never reference a framework-backed handler
directly. They go through `IosPermissionHandlerRegistry` and `IosServiceRegistry`, so that a
framework is linked only when its module is added. `scripts/check-ios-linkage.sh` checks this.

### Locking rules

Kotlin's `Mutex` is not reentrant, and a mistake here is a silent deadlock.

1. Never call a public method from inside `withLock { }` if that method takes the same lock.
2. A function that must be called while the lock is held is named `*Internal()`.
3. In a review of locking code, follow every call inside `withLock { }`.
4. A new lock in `PlatformGrantDelegate` comes with a `withTimeout`-wrapped test of the full
   `request()` path.

Also: release a process-wide guard only from the request that owns it (`compareAndSet`), do not
return silently from a branch of a request path that "cannot happen", and re-throw
`CancellationException` before catching `Exception` around a suspend call.

### Tests

- Every method of `PlatformGrantDelegate`, `request()` included, has at least one test that calls
  the real delegate, not a fake. On iOS it is wrapped in `withTimeout`.
- `grant-core/src/commonTest` is organised as `integration/`, `performance/`, `regression/`,
  `security/` and `system/`, with unit tests at the root.
- Reuse the fakes in `grant-testing` instead of writing new ones.

### Public API surface

All Kotlin modules use explicit-API mode and commit ABI dumps under `<module>/api/`. After an
intentional API change, run `./gradlew updateKotlinAbi` and commit the dumps in the same pull
request. `checkKotlinAbi` runs on macOS, because the Apple targets cannot be compiled on Linux.

`iosX64` tests run only in the `ios-x64-tests` CI job (Intel runner); Apple Silicon Macs cannot
run them.

### Publishing

Maintainers update `VERSION` in `create-grant-maven-bundle-auto.sh` and the `version` of every
published module, keep the script's `MODULES` array in step with `settings.gradle.kts`, run the
script, and upload the bundle to [Maven Central](https://central.sonatype.com/). All modules are
released with the same version. Apps must not mix module versions either: `AppGrant` ordinals are
inlined at compile time.

## 📄 License

By contributing, you agree that your contributions will be licensed under the Apache License 2.0.

## 🤝 Code of Conduct

This project follows the [Contributor Covenant](./CODE_OF_CONDUCT.md). By
participating, you are expected to uphold it — report unacceptable behavior
to the address listed there.

## 📞 Contact

- **Issues**: [GitHub Issues](https://github.com/brewkits/Grant/issues)
- **Email**: datacenter111@gmail.com

## 🙏 Thank You

Thank you for contributing to Grant! Your efforts help make this library better for everyone.

---

**Made with ❤️ by the Grant community**
