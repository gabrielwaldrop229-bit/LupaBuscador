package com.lupa.buscador

import android.Manifest
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Torch.init(this)
        setContent {
            LupaTheme {
                Surface(Modifier.fillMaxSize()) { SearchScreen() }
            }
        }
    }
}

@Composable
fun LupaTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val scheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun SearchScreen(vm: MainViewModel = viewModel()) {
    val ctx = LocalContext.current
    val activity = ctx as ComponentActivity

    var query by rememberSaveable { mutableStateOf("") }
    var hasContacts by remember { mutableStateOf(ctx.hasContactsPermission()) }
    var denied by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasContacts = granted
        denied = !granted
        if (granted) vm.loadContacts()
    }
    // Al volver de Ajustes (o al abrir) se vuelve a comprobar el permiso.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val g = ctx.hasContactsPermission()
        hasContacts = g
        if (g && vm.contacts.isEmpty()) vm.loadContacts()
    }

    val q = remember(query) { normalize(query.trim()) }
    val apps = remember(q, vm.apps) { if (q.isEmpty()) vm.apps else rank(vm.apps, q) { it.norm }.take(30) }
    val people = remember(q, vm.contacts) { if (q.isEmpty()) emptyList() else rank(vm.contacts, q) { it.norm }.take(8) }
    val sets = remember(q) { if (q.isEmpty()) emptyList() else rank(quickSettings, q) { it.norm }.take(6) }
    val hasWhatsApp = remember { ctx.isInstalled("com.whatsapp") }

    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show() }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 16.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).focusRequester(focus),
            placeholder = { Text("Buscar apps, contactos, ajustes…") },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("✕") } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                if (query.isNotBlank()) ctx.go(googleIntent(query.trim()))
            })
        )

        if (q.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(onClick = { ctx.go(googleIntent(query.trim())) }, label = { Text("Google") })
                AssistChip(onClick = { ctx.go(youtubeIntent(query.trim())) }, label = { Text("YouTube") })
                AssistChip(onClick = { ctx.go(playIntent(query.trim())) }, label = { Text("Play Store") })
            }
        }

        LazyColumn(Modifier.weight(1f)) {
            if (!hasContacts) item(key = "perm") {
                Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Permite acceder a tus contactos para buscarlos aquí.", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = {
                            val perm = Manifest.permission.READ_CONTACTS
                            if (denied && !activity.shouldShowRequestPermissionRationale(perm)) ctx.openAppDetails()
                            else permLauncher.launch(perm)
                        }) { Text(if (denied) "Ajustes" else "Permitir") }
                    }
                }
            }

            if (sets.isNotEmpty()) {
                item(key = "h-set") { Header("Ajustes") }
                items(sets, key = { "s-" + it.title }) { st ->
                    Text(st.title, Modifier.fillMaxWidth().clickable { st.run(ctx) }.padding(vertical = 14.dp),
                        style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (people.isNotEmpty()) {
                item(key = "h-con") { Header("Contactos") }
                items(people, key = { "c-" + it.name + it.number }) { ContactRow(it, hasWhatsApp, ctx) }
            }
            if (apps.isNotEmpty()) {
                if (q.isNotEmpty()) item(key = "h-app") { Header("Aplicaciones") }
                items(apps, key = { "a-" + it.pkg }) { app ->
                    Row(
                        Modifier.fillMaxWidth().clickable { ctx.openApp(app.pkg) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.width(16.dp))
                        Text(app.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            if (q.isNotEmpty() && apps.isEmpty() && people.isEmpty() && sets.isEmpty()) {
                item(key = "none") {
                    Text("Sin resultados en el teléfono. Prueba con los botones de búsqueda web.",
                        Modifier.padding(vertical = 16.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun Header(text: String) =
    Text(text, Modifier.padding(top = 12.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

@Composable
private fun ContactRow(c: ContactItem, whatsapp: Boolean, ctx: Context) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(c.name, style = MaterialTheme.typography.bodyLarge)
        Text(c.number, style = MaterialTheme.typography.bodySmall)
        Row {
            TextButton(onClick = { ctx.go(callIntent(c.number)) }) { Text("Llamar") }
            TextButton(onClick = { ctx.go(smsIntent(c.number)) }) { Text("SMS") }
            if (whatsapp) TextButton(onClick = { ctx.go(whatsappIntent(c.number)) }) { Text("WhatsApp") }
        }
    }
}
