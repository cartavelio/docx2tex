Run the same check as CI after `git submodule update --init --recursive`, with
Java 17, Bash, curl, unzip and sha256sum available:

```sh
bash tests/run-notes.sh /tmp/docx2tex-notes-results
```

Choose a new output directory for each run. The script verifies the pinned
Kotlin 2.4.21 compiler archive, compiles `Notes.kt` for JVM 17 with warnings as
errors, and runs the semantic checks using only JDK APIs. This is also the full
non-writing verification command used by CI. No formatter or analyzer is
configured in this existing XProc repository; no suppressions or baselines are
introduced. The test invokes the public `d2t` script with the bundled Saxon HE
engine. It generates original CC0 synthetic
DOCX inputs and checks raw importer Hub, final Hub and TeX: complex and simple
NOTEREF fields, repeated references, misleading bookmark names, unchanged saved
text, position/PAGEREF/REF/literal controls, both note bodies, and native x² math.
The same notes run without math to cover both output paths. Missing note roles
and simple links from the previous importer fail these assertions. Logs and
generated documents stay in the chosen directory; CI retains them as artifacts.
