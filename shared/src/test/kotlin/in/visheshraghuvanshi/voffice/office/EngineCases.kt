package `in`.visheshraghuvanshi.voffice.office

import java.io.File

/** The case file both engines run (voffice-core/rust/testdata/engine_cases.tsv). A missing file fails the test, so it can never skip in silence. */
object EngineCases {
    fun file(): File {
        val path = System.getProperty("engine.cases")
        val candidates = listOfNotNull(path, "../voffice-core/rust/testdata/engine_cases.tsv", "voffice-core/rust/testdata/engine_cases.tsv").map { File(it) }
        return candidates.firstOrNull { it.isFile } ?: throw AssertionError("engine_cases.tsv not found; looked at ${candidates.joinToString { it.absolutePath }}")
    }
}
