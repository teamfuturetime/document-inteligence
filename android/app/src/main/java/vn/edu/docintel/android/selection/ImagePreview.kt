package vn.edu.docintel.android.selection

import android.graphics.Bitmap

data class ImagePreview(val image: SelectedImage, val bitmap: Bitmap)

fun interface ImageSource {
    suspend fun read(uri: android.net.Uri): ImagePreview
}
