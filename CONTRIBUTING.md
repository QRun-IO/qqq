# Contributing to QQQ

## Sign and describe changes

Follow [KofTwentyTwo standards](https://git.kof22.com/KofTwentyTwo/standards). Use Conventional Commits such as `fix(api): preserve the selected record`. Sign each commit and include the Developer Certificate of Origin (DCO) sign-off with `git commit -S -s`. Include the required model attribution when applicable. Document any impact on metadata, permissions, generated clients and compatibility with existing applications. Use [private security reporting](SECURITY.md) for sensitive findings.

First off, thanks for taking the time to contribute! ❤️

QQQ is **open source** and welcomes contributions from the community. This document provides a quick overview - for detailed guides, see our [Complete Documentation Wiki](https://github.com/QRun-IO/qqq/wiki).

## 🚀 Quick Start

**New to QQQ?** Start with our [Developer Onboarding Guide](https://github.com/QRun-IO/qqq/wiki/Developer-Onboarding) to get your environment set up.

## 📚 Documentation & Guides

All detailed information is in our [Wiki](https://github.com/QRun-IO/qqq/wiki):

- **[🏠 Home](https://github.com/QRun-IO/qqq/wiki)** - Project overview
- **[🔧 Development](https://github.com/QRun-IO/qqq/wiki/Developer-Onboarding)** - Complete setup guide
- **[📝 Contribution Process](https://github.com/QRun-IO/qqq/wiki/Contribution-Guidelines)** - Detailed contribution workflow
- **[🔍 Code Standards](https://github.com/QRun-IO/qqq/wiki/Code-Review-Standards)** - Coding standards and review process
- **[🧪 Testing](https://github.com/QRun-IO/qqq/wiki/Testing)** - Testing strategy and requirements
- **[🏗️ Architecture](https://github.com/QRun-IO/qqq/wiki/High-Level-Architecture)** - System design and principles

## 🤝 How to Contribute

### **1. Report Issues**
Found a bug or have a feature request? [Create an issue](https://github.com/QRun-IO/qqq/issues).

### **2. Code Contributions**
Want to contribute code? Follow our [Contribution Guidelines](https://github.com/QRun-IO/qqq/wiki/Contribution-Guidelines).

**Key Requirements:**
- JDK 21 and the Maven wrapper
- Follow QQQ's [Code Review Standards](https://github.com/QRun-IO/qqq/wiki/Code-Review-Standards)
- Meet testing coverage requirements (80% instructions, 95% classes)
- Use conventional commit messages

### **3. Documentation**
Improve our docs by updating the [Wiki](https://github.com/QRun-IO/qqq/wiki) or suggesting improvements via issues.

## 🔧 Development Setup

Use JDK 21, Git and the checked-in Maven wrapper. The full suite needs a Docker-compatible engine for Testcontainers. The macOS tools under `qqq-dev-tools` are optional.

Run the same verification goal and filter sample as the [Gitea build](.gitea/workflows/build.yaml) from the repository root.

```bash
git clone https://git.kof22.com/QRun-IO/qqq.git
cd qqq
./mvnw -T1C -Dqqq.filterFuzzIterations=4096 -Dqqq.filterFuzzSeed=20261218 verify
```

On Windows use `.\mvnw.cmd` and a short, absolute Maven repository path. Use the full directory name instead of an 8.3 alias. Java child processes pass the classpath on the command line, and Jetty checks the real path of static resources. Reduce parallelism to `-T4` on machines with many cores.

Run `./mvnw clean install` when testing a downstream application against local framework artifacts. Before release, run the [extended filter checks](docs/security/fuzzing.md) and the [archive checks](README.md) for the candidate.

For complete setup instructions, see [Developer Onboarding](https://github.com/QRun-IO/qqq/wiki/Developer-Onboarding).

## 📋 Contribution Checklist

Before submitting your contribution:

- [ ] **Environment**: Development environment properly set up
- [ ] **Code Style**: Follows QQQ's [Code Review Standards](https://github.com/QRun-IO/qqq/wiki/Code-Review-Standards)
- [ ] **Testing**: All tests pass with required coverage
- [ ] **Documentation**: Updated relevant wiki pages
- [ ] **Commit Messages**: Follow conventional commit format

## 🆘 Getting Help

- **📖 [Wiki](https://github.com/QRun-IO/qqq/wiki)**: Start here for comprehensive guides
- **🐛 [Issues](https://github.com/QRun-IO/qqq/issues)**: Search existing issues or create new ones
- **💬 [Discussions](https://github.com/QRun-IO/qqq/discussions)**: Ask questions and get help

## 📄 Legal Notice

When contributing to this project, you must agree that you have authored 100% of the content, that you have the necessary rights to the content, and that the content you contribute may be provided under the project license.

## 🏢 About Kingsrook

QQQ is built by **[Kingsrook](https://qrun.io)** - making engineers more productive through intelligent automation and developer tools.

---

**Ready to contribute?** [Start with our Developer Onboarding Guide](https://github.com/QRun-IO/qqq/wiki/Developer-Onboarding)!

