# CapyXT

<img src="./site/capyxt.png" width="100px"> 

_CapyXT is a community fork of [Capy Reader](https://github.com/jocmp/capyreader), a smallish RSS reader with support for Feedbin, FreshRSS, Miniflux and local feeds._

![Tests](https://github.com/jocmp/capyreader/actions/workflows/test.yml/badge.svg) <a href="https://hosted.weblate.org/engage/capy-reader/">
 <img src="https://hosted.weblate.org/widget/capy-reader/strings/svg-badge.svg" alt="Translation status" />
</a>

## About

CapyXT is an independent fork of Capy Reader and is not affiliated with the upstream project.

**Original project:** [Capy Reader](https://github.com/jocmp/capyreader)

This fork (CapyXT) keeps the source namespace `com.capyreader.app` while using its own application ID, app name, version label, launcher icon, and About attribution.

## New features CapyXT introduced

- A `Forever` option for history retension.
- Export read history as an RSS 2.0 file.
- Export article as PNG or HTML.
- Paragraph-by-paragraph bilingual translation based on LLM. OpenAI-Compatible provider by default. Also supports opencode/opencode-go.
- Optional SSH tunnel to establish the connection with custom RSS server.
- Bionic Reading.
- Single-article refresh from the source server in the reader.
- Tunnel-aware RSS favicon and server-image loading for SSH accounts.
- New CapyXT launcher icon.

## version control

| field | upstream | capyxt |
| --- | --- | --- |
| versionname | 2026.12.1219 | 2026.12.1219-XT4 |
| versioncode | 1219 | 612194 |
| tag | 2026.12.1219 | 6.1219.4 |

`XT4` -> version of our feature 'extension'

`612194` -> **6** means 2026 and **4** means XT4

## Change Log

- 2026.12.1219-XT4 versioncode 12194
	- step. First release.
	- feat. New app icon.
	- feat. Add re-fetch button for articles.
	- feat. Keep the SSH-mode Server URL optional again so HTTPS host/SNI and subpaths can be preserved.
	- fix. Now ok fetching RSS favicons while using SSH tunnel.

- 2026.12.1219-XT3 versioncode 12193
	- feat. Hide the original server URL when the SSH tunnel is enabled and derive an HTTP URL from the forwarding target, port and optional path prefix.
	- feat. Add the OpenCode Go OpenAI-compatible translation provider.
	- feat. Add bionic reading.

- 2026.12.1219-XT2 versioncode 12192
	- feat. Add SSH tunnel support.
	- fix. Bug several problems.

- 2026.12.1219-XT1 versioncode 12191
	- step. First avaible version.
	- feat. Translation based on LLM api.
	- feat. Add "never" option for history keeping.
	- feat. Keep using black-white icon during unstable dev period.
