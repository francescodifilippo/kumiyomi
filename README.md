<div align="center">

# Kumiyomi

### A modular, accessible manga reader
Kumiyomi (組み読み, "modular reading") is a fork of [Mihon](https://github.com/mihonapp/mihon) built around a reader plugin API.

[![License: Apache-2.0](https://img.shields.io/github/license/francescodifilippo/kumiyomi?labelColor=27303D&color=0877d2)](/LICENSE)

*Requires Android 8.0 or higher.*

## Why a fork

Kumiyomi adds extension points to the reader so that independently developed plugins can provide reading features: structured text layers, text-to-speech, accessible dialogue navigation, translation. The proposal was first made upstream in [mihonapp/mihon#4295](https://github.com/mihonapp/mihon/issues/4295), which is out of scope for Mihon.

The first planned plugin is ACBF-izer, which reads [ACBF](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF) text layers and shows them as overlays anchored to the page, without modifying the artwork.

Kumiyomi installs alongside Mihon under its own package name (`app.kumiyomi`). Please report Kumiyomi issues [here](https://github.com/francescodifilippo/kumiyomi/issues), not to Mihon.

## Features

<div align="left">

Everything Mihon offers, including:

* Local reading of content.
* A configurable reader with multiple viewers, reading directions and other settings.
* Tracker support: [MangaBaka](https://mangabaka.org), [MyAnimeList](https://myanimelist.net/), [AniList](https://anilist.co/), [Kitsu](https://kitsu.app/), [MangaUpdates](https://mangaupdates.com), [Shikimori](https://shikimori.one), [Bangumi](https://bgm.tv/), and [Hikka](https://hikka.io/) support.
* Categories to organize your library.
* Light and dark themes.
* Schedule updating your library for new chapters.
* Create backups locally to read offline or to your desired cloud service.

</div>

## Contributing

[Code of conduct](./CODE_OF_CONDUCT.md) · [Contributing guide](./CONTRIBUTING.md)

Pull requests are welcome. For major changes, please open an issue first to discuss what you would like to change.

### Credits

Kumiyomi is built on the work of the Mihon contributors. Thank you to all of them!

<a href="https://github.com/mihonapp/mihon/graphs/contributors">
    <img src="https://contrib.rocks/image?repo=mihonapp/mihon" alt="Mihon app contributors" title="Mihon app contributors" width="800"/>
</a>

### Disclaimer

The developer(s) of this application does not have any affiliation with the content providers available, and this application hosts zero content.

### License

<pre>
Copyright © 2015 Javier Tomás
Copyright © 2024 Mihon Open Source Project

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
</pre>

</div>
