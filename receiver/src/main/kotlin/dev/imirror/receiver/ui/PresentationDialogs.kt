// SPDX-License-Identifier: GPL-3.0-only
package dev.imirror.receiver.ui

import android.app.AlertDialog
import android.content.Context
import dev.imirror.receiver.R
import dev.imirror.receiver.settings.AppSettings

object PresentationDialogs {
    fun aspectLabel(mode: String) = when (mode) {
        "fill" -> R.string.controls_fill; "crop" -> R.string.controls_crop
        "16:9" -> R.string.controls_wide; "4:3" -> R.string.controls_classic; else -> R.string.controls_fit
    }
    fun resolution(context: Context, current: String, onSelected: (String) -> Unit): AlertDialog =
        AlertDialog.Builder(context).setTitle(R.string.controls_resolution_title)
            .setSingleChoiceItems(arrayOf(context.getString(R.string.controls_720), context.getString(R.string.controls_1080),
                context.getString(R.string.controls_1440)), AppSettings.RESOLUTIONS.indexOf(current)) { dialog, index ->
                onSelected(AppSettings.RESOLUTIONS[index]); dialog.dismiss()
            }.setNegativeButton(android.R.string.cancel, null).create()
    fun aspect(context: Context, current: String, onSelected: (String) -> Unit): AlertDialog =
        AlertDialog.Builder(context).setTitle(R.string.controls_aspect_title)
            .setSingleChoiceItems(AppSettings.ASPECTS.map { context.getString(aspectLabel(it)) }.toTypedArray(),
                AppSettings.ASPECTS.indexOf(current)) { dialog, index ->
                onSelected(AppSettings.ASPECTS[index]); dialog.dismiss()
            }.setNegativeButton(android.R.string.cancel, null).create()
}
