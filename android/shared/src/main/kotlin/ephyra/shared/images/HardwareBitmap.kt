package ephyra.shared.images

import android.graphics.Bitmap

/** In the GPU's memory from the start, so the first frame that shows it does not have to copy it there */
fun Bitmap.toHardwareBitmap(): Bitmap = copy(Bitmap.Config.HARDWARE, false) ?: this
