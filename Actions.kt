package com.lupa.buscador

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast

/** Lanza un intent sin cerrarse si no existe la pantalla; por defecto cierra la lupa (estilo Spotlight). */
fun Context.go(intent: Intent, finish: Boolean = true) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        if (finish) (this as? Activity)?.finish()
    } catch (e: Exception) {
        Toast.makeText(this, "No se pudo abrir", Toast.LENGTH_SHORT).show()
    }
}

fun Context.hasContactsPermission() =
    checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

@Suppress("DEPRECATION")
fun Context.isInstalled(pkg: String): Boolean = try {
    if (Build.VERSION.SDK_INT >= 33) packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
    else packageManager.getPackageInfo(pkg, 0)
    true
} catch (e: Exception) { false }

fun Context.openApp(pkg: String) {
    val i = packageManager.getLaunchIntentForPackage(pkg)
    if (i != null) go(i) else Toast.makeText(this, "No se pudo abrir", Toast.LENGTH_SHORT).show()
}

fun Context.openAppDetails() =
    go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")), finish = false)

// ---- Búsquedas directas ----
fun googleIntent(q: String) = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(q)}"))
fun youtubeIntent(q: String) = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(q)}"))
fun playIntent(q: String) = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=${Uri.encode(q)}&c=apps"))

// ---- Contactos ----
private fun clean(n: String) = n.filter { it.isDigit() || it == '+' }
fun callIntent(n: String) = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${clean(n)}"))       // sin permiso CALL_PHONE
fun smsIntent(n: String) = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${clean(n)}"))
fun whatsappIntent(n: String) =
    Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${n.filter { it.isDigit() }}")).setPackage("com.whatsapp")

// ---- Linterna (setTorchMode no requiere permiso de cámara) ----
object Torch {
    private var on = false
    private var registered = false

    fun init(ctx: Context) {
        if (registered) return
        val cm = ctx.applicationContext.getSystemService(CameraManager::class.java)
        cm.registerTorchCallback(object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { on = enabled }
        }, null)
        registered = true
    }

    fun toggle(ctx: Context) {
        try {
            val cm = ctx.getSystemService(CameraManager::class.java)
            val id = cm.cameraIdList.firstOrNull {
                val c = cm.getCameraCharacteristics(it)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }
            if (id == null) Toast.makeText(ctx, "Sin flash disponible", Toast.LENGTH_SHORT).show()
            else cm.setTorchMode(id, !on)
        } catch (e: Exception) {
            Toast.makeText(ctx, "No se pudo usar la linterna", Toast.LENGTH_SHORT).show()
        }
    }
}

// ---- Ajustes rápidos ----
class QuickSetting(val title: String, keywords: String, val run: (Context) -> Unit) {
    val norm = normalize("$title $keywords")
}

private fun s(title: String, kw: String, action: String) =
    QuickSetting(title, kw) { it.go(Intent(action)) }

val quickSettings: List<QuickSetting> = listOf(
    QuickSetting("Linterna", "flash luz torch") { Torch.toggle(it) },
    s("Wi-Fi", "wifi internet red inalambrica", Settings.ACTION_WIFI_SETTINGS),
    s("Bluetooth", "auriculares conectar", Settings.ACTION_BLUETOOTH_SETTINGS),
    s("Datos móviles", "red movil sim operador", Settings.ACTION_DATA_ROAMING_SETTINGS),
    s("Modo avión", "airplane vuelo", Settings.ACTION_AIRPLANE_MODE_SETTINGS),
    s("Pantalla y brillo", "display brillo tiempo espera", Settings.ACTION_DISPLAY_SETTINGS),
    s("Sonido", "tono timbre vibracion silencio", Settings.ACTION_SOUND_SETTINGS),
    QuickSetting("Volumen", "audio multimedia") {
        it.go(Intent(Settings.Panel.ACTION_VOLUME))
    },
    s("Batería", "consumo uso bateria energia", Intent.ACTION_POWER_USAGE_SUMMARY),
    s("Ahorro de batería", "saver ahorro energia", Settings.ACTION_BATTERY_SAVER_SETTINGS),
    s("Ubicación", "gps localizacion", Settings.ACTION_LOCATION_SOURCE_SETTINGS),
    s("NFC", "pago contactless", Settings.ACTION_NFC_SETTINGS),
    s("Almacenamiento", "espacio memoria", Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
    s("Aplicaciones", "apps permisos desinstalar", Settings.ACTION_APPLICATION_SETTINGS),
    s("Accesibilidad", "texto tamano lector", Settings.ACTION_ACCESSIBILITY_SETTINGS),
    s("Idioma", "language", Settings.ACTION_LOCALE_SETTINGS),
    s("Fecha y hora", "reloj zona horaria", Settings.ACTION_DATE_SETTINGS),
    s("Ajustes", "configuracion settings sistema", Settings.ACTION_SETTINGS),
)
