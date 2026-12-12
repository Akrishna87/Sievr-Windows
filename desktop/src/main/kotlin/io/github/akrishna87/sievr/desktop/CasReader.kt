package io.github.akrishna87.sievr.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
import org.apache.pdfbox.text.PDFTextStripper
import java.io.File

/** Opens a CAS PDF with its password and extracts its text, all on this PC. */
object CasReader {
    sealed interface Outcome {
        data class Read(val text: String) : Outcome
        data object WrongPassword : Outcome
        data class Failed(val message: String) : Outcome
    }

    suspend fun read(file: File, password: String): Outcome = withContext(Dispatchers.Default) {
        try {
            val text = PDDocument.load(file, password).use { doc ->
                PDFTextStripper().apply { sortByPosition = true }.getText(doc)
            }
            Outcome.Read(text)
        } catch (_: InvalidPasswordException) {
            Outcome.WrongPassword
        } catch (e: Exception) {
            Outcome.Failed("Couldn't read that PDF (${e.javaClass.simpleName}). Is it a CAS from CAMS, KFintech, MF Central, NSDL or CDSL?")
        } catch (e: OutOfMemoryError) {
            Outcome.Failed("That PDF is too large to read. Request a Summary statement instead of a Detailed one.")
        }
    }
}
