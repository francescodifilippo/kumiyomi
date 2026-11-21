# Plugin-written documents live in app storage, and translation and OCR require a download

Documents that plugins write, such as ACBF files with OCR text or translations, are stored as chapter documents in Kumiyomi's private storage and keyed to the chapter. They are not written next to the chapter's files. Translation and OCR run only on downloaded chapters, so page images are local and stable. A translation costs time and ChatGPT plan usage, so it must survive Mihon's "delete after reading" and manual download cleanup. The user's own CBZ files and folders are never modified. Reading ACBF with Fukidashi needs no download: it also reads documents found inside a CBZ, imported through the Storage Access Framework, or placed by the user as a sidecar.

## Considered Options

- **Write next to the downloaded chapter.** The files would be visible and included in file backups, but deleting the download would delete the translation too.
