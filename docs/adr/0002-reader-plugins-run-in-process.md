# Reader plugins run in-process

Reader plugins are separate APKs loaded into the app process, the same way Mihon loads source extensions. They compile against a dedicated, versioned reader plugin API module, kept apart from `source-api`. We accept the lack of isolation: a plugin has every app permission and can crash the reader. Users already accept this trust model for source extensions, and a bound-service design costs too much for a one-developer fork. Because plugins describe content instead of drawing it (ADR 0003), the API stays data-only, so a later move to an out-of-process model remains possible.

## Considered Options

- **Bound service over AIDL in a separate process.** Gives real isolation and crash containment. Rejected for now because of a Parcelable API frozen at first release, the 1 MB Binder limit (page images would need file descriptors) and asynchronous calls everywhere.
- **Modules compiled into the app.** Cheapest option, but it allows no third-party plugins, which contradicts ADR 0001.
