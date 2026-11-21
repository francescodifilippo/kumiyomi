# Reader plugins get their own loader and trust list

Reader plugins are discovered by a dedicated loader. It uses its own manifest feature, its own supported API versions and its own trust list. It does not extend `ExtensionLoader`, and it shares only the signature and class-loading utilities. Trusting a source extension never implies trusting a reader plugin, and the two add-on types keep separate identifiers and management screens. This also leaves the upstream source extension code untouched, which keeps merges from Mihon simple. The loader ships in the first plugin milestone, so even the sample plugin is a separate APK. Built-in plugins exist only in tests, so that class loading, API versioning and R8 keep rules are exercised from the start.

## Considered Options

- **Teach `ExtensionLoader` to recognise reader plugins.** Less code, but it would mix the two trust decisions and patch upstream code that changes often.
- **Compile plugins into the app first and add the loader later.** Faster to a first overlay, but it would hide the class-loading and versioning problems until late.
