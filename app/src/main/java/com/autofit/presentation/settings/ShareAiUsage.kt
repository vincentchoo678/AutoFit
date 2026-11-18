package com.autofit.presentation.settings

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** DEBUG builds only (the button is hidden otherwise; the FileProvider lives in src/debug). Shares token counts, no content. */
fun shareAiUsage(context: Context, file: File, title: String = "Export AI usage") {
    if (!file.exists()) return
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.debugfileprovider", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/csv")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
