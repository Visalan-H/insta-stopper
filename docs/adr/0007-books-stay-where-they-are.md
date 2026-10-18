# Books stay where they are

The app never copies a PDF. The user picks a file with the system file picker, and the app keeps a persistable read grant on its URI. That needs no storage permission and costs no extra space.

## Consequences

If the user moves or deletes a file, the grant breaks. The reader shows "This book moved or was deleted." and offers to remove the Book. Reading progress is tied to the URI, so the same file under a new path counts as a new Book.
