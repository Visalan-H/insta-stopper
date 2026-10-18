# Built-in PDF renderer

The reader draws pages with Android's own `PdfRenderer`. No PDF library is bundled. Libraries such as PdfiumAndroid or MuPDF add 5 to 15 MB of native code per CPU type. The app is about 1 MB, and keeping it light was a requirement.

## Consequences

The reader has no text search, no text selection, no links and no table of contents. Rendering also runs one page at a time on one thread. If any of those matter later, a library is the only way, and the size goal goes with it.
