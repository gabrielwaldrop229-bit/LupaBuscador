package com.lupa.buscador

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.Normalizer

data class AppItem(val label: String, val pkg: String, val icon: ImageBitmap, val norm: String)
data class ContactItem(val name: String, val number: String, val norm: String)

private val diacritics = Regex("\\p{Mn}+")

/** Minúsculas y sin acentos, para que "camara" encuentre "Cámara". */
fun normalize(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(diacritics, "")

/** Filtra y ordena: primero los que empiezan por q, luego palabras que empiezan, luego el resto. */
fun <T> rank(items: List<T>, q: String, text: (T) -> String): List<T> =
    items.mapNotNull { item ->
        val t = text(item)
        when {
            t.startsWith(q) -> 0 to item
            t.contains(" $q") -> 1 to item
            t.contains(q) -> 2 to item
            else -> null
        }
    }.sortedBy { it.first }.map { it.second }

class MainViewModel(app: Application) : AndroidViewModel(app) {
    var apps by mutableStateOf<List<AppItem>>(emptyList()); private set
    var contacts by mutableStateOf<List<ContactItem>>(emptyList()); private set

    init {
        viewModelScope.launch(Dispatchers.Default) { apps = loadApps(app.packageManager) }
    }

    @Suppress("DEPRECATION")
    private fun loadApps(pm: PackageManager): List<AppItem> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val infos = if (Build.VERSION.SDK_INT >= 33)
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        else pm.queryIntentActivities(intent, 0)
        return infos.map { ri ->
            val label = ri.loadLabel(pm).toString()
            AppItem(label, ri.activityInfo.packageName,
                ri.loadIcon(pm).toBitmap(96, 96).asImageBitmap(), normalize(label))
        }.distinctBy { it.pkg }.sortedBy { it.norm }
    }

    fun loadContacts() {
        viewModelScope.launch(Dispatchers.IO) {
            val list = mutableListOf<ContactItem>()
            try {
                getApplication<Application>().contentResolver.query(
                    Phone.CONTENT_URI,
                    arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER),
                    null, null, "${Phone.DISPLAY_NAME} COLLATE NOCASE ASC"
                )?.use { c ->
                    val iName = c.getColumnIndexOrThrow(Phone.DISPLAY_NAME)
                    val iNum = c.getColumnIndexOrThrow(Phone.NUMBER)
                    while (c.moveToNext()) {
                        val name = c.getString(iName) ?: continue
                        val num = c.getString(iNum) ?: continue
                        list += ContactItem(name, num, normalize(name) + " " + num.filter { it.isDigit() })
                    }
                }
            } catch (_: SecurityException) { /* permiso revocado: lista vacía */ }
            contacts = list.distinctBy { it.name to it.number.filter { ch -> ch.isDigit() } }
        }
    }
}
