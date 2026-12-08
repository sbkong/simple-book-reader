package com.irochi.simplebookreader.app

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.OpenableColumns
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.domain.library.ImportCandidate
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
class PickedFileTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun aPickedFileIsNamedTheWayThePickerShowedIt() {
        ShadowContentResolver.registerProviderInternal("picker", NamedFiles("밑바닥부터 시작하는 딥러닝4.pdf"))
        val uri = Uri.parse("content://picker/document/42")

        val candidate = candidateFor(context.contentResolver, uri)

        assertEquals(ImportCandidate("밑바닥부터 시작하는 딥러닝4.pdf", "content://picker/document/42"), candidate)
    }

    @Test
    fun aFileWhoseNameIsUnknownFallsBackToTheEndOfItsAddress() {
        ShadowContentResolver.registerProviderInternal("nameless", NamedFiles(null))
        val uri = Uri.parse("content://nameless/folder/report.pdf")

        assertEquals("report.pdf", candidateFor(context.contentResolver, uri).fileName)
    }
}

private class NamedFiles(private val name: String?) : ContentProvider() {
    override fun onCreate() = true

    override fun query(
        uri: Uri,
        columns: Array<String>?,
        where: String?,
        args: Array<String>?,
        order: String?,
    ): Cursor =
        MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { if (name != null) addRow(arrayOf(name)) }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0

    override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
}
