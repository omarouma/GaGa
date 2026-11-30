package app.gagachat.security

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guard test: a Firebase *service-account* private key must never ship inside
 * the app.
 *
 * The service-account JSON can mint admin credentials for the whole project, so
 * it belongs only in Supabase Edge Function secrets — never in the APK, never in
 * `assets/`, never in `res/raw/`, and never checked into the repository. This
 * test fails the build if any of those markers appear in the app's shipped
 * source set.
 *
 * It is intentionally a *content* check rather than a filename check: renaming
 * the file must not defeat it.
 */
class NoServiceAccountInAppTest {

    private val forbiddenMarkers = listOf(
        "BEGIN PRIVATE KEY",
        "\"private_key\"",
        "firebase-adminsdk",
        "client_email",
    )

    @Test
    fun appSourceSetContainsNoServiceAccountCredentials() {
        val roots = listOf(
            File("src/main"),
            File("src/release"),
        ).filter { it.exists() }

        assertTrue("Expected at least one source set to scan", roots.isNotEmpty())

        val offenders = mutableListOf<String>()
        roots.forEach { root ->
            root.walkTopDown()
                .filter { it.isFile }
                .filter { it.extension.lowercase() in setOf("json", "kt", "java", "xml", "properties", "pem", "txt", "env") }
                .forEach { file ->
                    val text = runCatching { file.readText() }.getOrDefault("")
                    forbiddenMarkers.forEach { marker ->
                        if (text.contains(marker, ignoreCase = true)) {
                            offenders += "${file.path} contains '$marker'"
                        }
                    }
                }
        }

        assertTrue(
            "Service-account credentials must never be embedded in the app:\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun noServiceAccountJsonFilesAreBundled() {
        val bundled = listOf(File("src/main/assets"), File("src/main/res/raw"))
            .filter { it.exists() }
            .flatMap { dir ->
                dir.walkTopDown().filter { it.isFile }.map { it.name }.toList()
            }
            .filter { name ->
                name.contains("adminsdk", ignoreCase = true) ||
                    name.contains("service-account", ignoreCase = true) ||
                    name.contains("serviceaccount", ignoreCase = true)
            }

        assertTrue("Service-account files bundled: $bundled", bundled.isEmpty())
    }
}
