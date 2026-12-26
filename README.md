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

## CapyXT features

- History retention includes a `Forever` option, and the storage settings can export read history as an RSS 2.0 file.
- The reader share button opens a panel for exporting the article as an image to `Download/capy-xt/export/img`, exporting a single RSS 2.0 item to `Download/capy-xt/export/rss`, or sharing the article URL.
- Paragraph-by-paragraph bilingual translation supports custom OpenAI-compatible Chat Completions endpoints and an OpenCode Go provider preset. It includes a user-configured model, target language, local translation cache, persistent font settings, and per-paragraph or global collapse controls. OpenCode Go uses `https://opencode.ai/inference/go/openai/v1`, lists chat-completions models from `https://opencode.ai/inference/go/v1/models`, identifies requests as CapyXT, and sends a stable `x-opencode-session` header per translation session.
- XT2 adds an optional SSH tunnel to the FreshRSS, Miniflux and Reader login pages. The form accepts an SSH host, port, username, password or imported/pasted private key, an editable remote target host (default `127.0.0.1`), a remote service port, and the existing RSS service credentials. A connection test shows per-step progress and error logs, including RSS credential verification. SSH credentials are encrypted with an Android Keystore key; the SSH host key uses first-use trust and is stored per account. XT2 removes accounts created by earlier builds on first launch while keeping global app settings.
- XT3 hides the original server URL when the SSH tunnel is enabled and no longer requires it. The app derives the HTTP service URL from the forwarding target host, port and an optional service path prefix before applying the FreshRSS, Miniflux or Reader API path.
- XT3 adds optional Bionic Reading to article prose: the leading letters of Latin, Greek and Cyrillic words are bolded while code, math, headings and translations are skipped. A reader toolbar button toggles it for the current article only, starting from the global "Bionic reading" switch in Reader settings.

## Download

Upstream Capy Reader releases remain available from the original project:

- [Google Play][gplay_link]
- [F-Droid][fdroid_link]
- [IzzyOnDroid][izzy_link]
- [GitHub Releases][github_link]

CapyXT uses the package name `cc.moonlink.capyxt` and is installed separately from the upstream app. The links above are for upstream Capy Reader builds.

Capy Reader is free across all sources. It is available for devices running Android 11 or later.

### Releases

- Google Play and F-Droid releases of upstream Capy Reader happen every week or so depending on new features, bugfixes and translations.
- Upstream nightly releases are a separate package marked with a "-nightly" suffix. These are unstable, untested builds. CapyXT builds use the `cc.moonlink.capyxt` package name across build types.

## Reporting a bug

Bug reports are always welcome and are a top priority. Please search the [discussions](https://github.com/jocmp/capyreader/discussions) first and issues to make sure the bug is new and hasn't been reported yet.

Upstream discussions and the links below refer to Capy Reader. For CapyXT-specific issues, please contact the branch developer at [github.com/Syerain](https://github.com/Syerain).

If you're in doubt or run into an unreported issue, go ahead and submit a bug report. Please include details like app version, OS version, and steps to reproduce the bug. Screenshots are also useful!

[Report a bug](https://github.com/jocmp/capyreader/discussions/new?category=bugs)

## Feature Requests

If you have questions or a general feature request, please post them to discussions as a [feature request](https://github.com/jocmp/capyreader/discussions/new?category=feature-requests).

### Full Content Support

Sometimes Capy's full content mode doesn't work as expected on a site due to the chaos of the web.

When this happens, please submit a separate issue to support full content for that site: [Full Content Request form](https://github.com/jocmp/capyreader/discussions/categories/full-content-request)

Writing and verifying full content parsers can be time consuming. If you find this useful, [consider donating](https://ko-fi.com/capyreader) to show your support.

## Roadmap

Check out the [project roadmap](https://github.com/users/jocmp/projects/3) to see what's currently in progress and on deck.

## Contributing

### Translations

Translations are hosted on [Weblate](https://hosted.weblate.org/projects/capy-reader) and are open to everyone to add or update translations. If you don't see your language, feel free to add it!

### Pull Requests

If you want to create a pull request **please ask first.** This will save time in review, and save your time writing code if it doesn't fit for the app.

## Building the app

### Getting Started

1. Clone this repository
2. Install [Android Studio](https://developer.android.com/studio) if you don't have it already
3. Sync Gradle
4. In the toolbar, go to Run > Run 'app'

#### Build a signed release (Optional)

By default the app will build with a debug keystore. Follow the instructions below to build a signed release.

1. Ensure you have a keystore with the name `release.keystore` in the root directory.
2. Next, create a file called `secrets.properties`, also in the root directory, with the following values

    ```properties
    key_alias=
    store_password=
    key_password=
    ```


[gplay_link]: https://play.google.com/store/apps/details?id=com.capyreader.app
[fdroid_link]: https://f-droid.org/packages/com.capyreader.app/
[izzy_link]: https://apt.izzysoft.de/fdroid/index/apk/com.capyreader.app
[izzy_img]: https://img.shields.io/endpoint?url=https://apt.izzysoft.de/fdroid/api/v1/shield/com.capyreader.app&label=IzzyOnDroid
[github_link]: https://github.com/jocmp/capyreader/releases/latest
[github_img]: https://img.shields.io/github/v/release/jocmp/capyreader?logo=GitHub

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