package com.alhuda.smartclinic.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.alhuda.smartclinic.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

object AppState {
    var pendingExport by mutableStateOf<File?>(null)
    var busy by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)
    var pinRequest by mutableStateOf(false)
    var themeMode by mutableStateOf(0)

    /** يجهّز ملف تصدير في الخلفية ثم يعرض خيارات المشاركة/الحفظ */
    fun export(label: String, block: suspend () -> File) {
        busy = label
        Store.scope.launch {
            try {
                val f = block()
                withContext(Dispatchers.Main) { busy = null; pendingExport = f }
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) { busy = null; message = "تعذر التصدير: ${e.message}" }
            }
        }
    }
}
