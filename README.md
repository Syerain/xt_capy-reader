# CapyXT

<img src="./site/capy.png" width="100px">

_CapyXT is a community fork of [Capy Reader](https://github.com/jocmp/capyreader), a smallish RSS reader with support for Feedbin, FreshRSS, Miniflux and local feeds._

![Tests](https://github.com/jocmp/capyreader/actions/workflows/test.yml/badge.svg) <a href="https://hosted.weblate.org/engage/capy-reader/">
 <img src="https://hosted.weblate.org/widget/capy-reader/strings/svg-badge.svg" alt="Translation status" />
</a>

## Attribution

CapyXT is an independent fork of Capy Reader and is not affiliated with the upstream project.

- **Original project:** [Capy Reader](https://github.com/jocmp/capyreader) by the original developer [jocmp](https://github.com/jocmp)
- **Branch developer:** [Syerain](https://github.com/Syerain)
- **Application ID:** `cc.moonlink.capyxt`
- **Version:** `2026.12.1219-XT3` (`versionCode` 12193; downstream builds append a digit, e.g. 12194, 12195)
- **License:** GNU General Public License v3.0 (see [LICENSE](./LICENSE)), the same license as the original project

This fork keeps the source namespace `com.capyreader.app` while using its own application ID, app name, version label, launcher icon, and About attribution.

## New features CapyXT introduced

- A `Forever` option for history retension.
- Export read history as an RSS 2.0 file.
- Export article as PNG or HTML.
- Paragraph-by-paragraph bilingual translation based on LLM. OpenAI-Compatible provider by default. Also supports opencode/opencode-go.
- Optional SSH tunnel to establish the connection with custom RSS server.
- Bionic Reading.

## About

CapyXT uses the package name `cc.moonlink.capyxt` and is installed separately from the upstream app.

Capy Reader is free across all sources. It is available for devices running Android 11 or later.

## Change Log

- 2026.12.1219-XT3 versioncode 12193
	- feat. Hide the original server URL when the SSH tunnel is enabled and derive an HTTP URL from the forwarding target, port and optional path prefix.
	- feat. Add the OpenCode Go OpenAI-compatible translation provider.
	- feat. Add bionic reading for article prose with a per-article reader toolbar toggle and a global default setting.

- 2026.12.1219-XT2 versioncode 12192
	- feat. Add SSH tunnel support.
	- fix. Bug several problems.

- 2026.12.1219-XT1 versioncode 12191
	- step. First avaible version.
	- feat. Translation based on LLM api.
	- feat. Add "never" option for history keeping.
	- feat. Keep using black-white icon during unstable dev period.