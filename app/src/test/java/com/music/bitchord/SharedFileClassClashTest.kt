package com.music.bitchord

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A Kotlin file compiles to a class named after its package and file name. If the phone
 * and a shared module both have, say, ui/screens/CrateDigging.kt, the APK keeps only one
 * of the two classes and the phone crashes with NoSuchMethodError when it calls the other.
 */
class SharedFileClassClashTest {

    private val jvmName = Regex("""@file:JvmName\("(\w+)"\)""")
    private val packageLine = Regex("""^package\s+([\w.]+)""", RegexOption.MULTILINE)

    private fun fileClasses(root: File): Map<String, File> =
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.associateBy { file ->
            val head = file.readText().take(4000)
            val pkg = packageLine.find(head)?.groupValues?.get(1).orEmpty()
            "$pkg." + (jvmName.find(head)?.groupValues?.get(1) ?: file.nameWithoutExtension + "Kt")
        }

    @Test
    fun phoneFilesDoNotShareAClassNameWithSharedModules() {
        val phone = fileClasses(File("src/main"))
        val shared = listOf("../shared/src", "../sharedUi/src")
            .flatMap { root -> File(root).listFiles().orEmpty().filter { "Test" !in it.name && "test" !in it.name } }
            .map(::fileClasses)
            .fold(emptyMap<String, File>()) { all, next -> all + next }
        assertTrue("shared source folders were not found", shared.isNotEmpty())
        val clashes = phone.keys.intersect(shared.keys).map { "$it: ${phone[it]} and ${shared[it]}" }
        assertTrue("Rename one file of each pair:\n" + clashes.joinToString("\n"), clashes.isEmpty())
    }
}
