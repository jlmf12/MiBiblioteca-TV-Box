package com.mibiblioteca.tv

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Repo.init(this)
        pedirPermisos()
        setContent { BibliotecaApp() }
    }

    private fun pedirPermisos() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!android.os.Environment.isExternalStorageManager()) {
                try {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
                    )
                } catch (e: Exception) {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
            }
        } else if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), 100)
        }
    }

    private fun reproducir(files: List<MediaFile>, index: Int) {
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra("paths", files.map { it.path }.toTypedArray())
            putExtra("index", index)
        })
    }

    @Composable
    private fun BibliotecaApp() {
        var pantalla by remember { mutableStateOf("biblioteca") }
        var seleccionada by remember { mutableStateOf<Group?>(null) }
        @Suppress("UNUSED_VARIABLE")
        val tick = Repo.tick // fuerza la recomposición cuando el escáner avanza
        val scope = rememberCoroutineScope()

        MaterialTheme {
            Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
                when (pantalla) {
                    "ajustes" -> PantallaAjustes(onVolver = { pantalla = "biblioteca" })
                    "detalle" -> {
                        val g = seleccionada
                        if (g != null) {
                            PantallaDetalle(
                                group = g,
                                onVolver = { pantalla = "biblioteca" },
                                onReproducir = { files, i -> reproducir(files, i) }
                            )
                        } else {
                            pantalla = "biblioteca"
                        }
                    }
                    else -> PantallaBiblioteca(
                        onAjustes = { pantalla = "ajustes" },
                        onAbrir = { g -> seleccionada = g; pantalla = "detalle" },
                        onActualizar = { scope.launch { Repo.refresh() } }
                    )
                }
            }
        }
    }

    @Composable
    private fun PantallaBiblioteca(onAjustes: () -> Unit, onAbrir: (Group) -> Unit, onActualizar: () -> Unit) {
        val grupos = Repo.groups.values.toList()
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Mi Biblioteca", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Spacer(Modifier.weight(1f))
                Button(onClick = onActualizar, enabled = !Repo.busy) { Text(if (Repo.busy) "..." else "Actualizar") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onAjustes) { Text("Ajustes") }
            }
            Text(Repo.status, color = Color(0xFF9AA5B1), modifier = Modifier.padding(top = 8.dp))
            if (Repo.folders.isEmpty()) {
                Text(
                    "Aún no hay carpetas. Ve a Ajustes y añade la ruta donde están tus vídeos.",
                    color = Color.White,
                    modifier = Modifier.padding(top = 24.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(grupos, key = { it.key }) { g ->
                    Card(modifier = Modifier.fillMaxWidth().clickable { onAbrir(g) }) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (g.poster != null) {
                                AsyncImage(
                                    model = "https://image.tmdb.org/t/p/w185${g.poster}",
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(54.dp, 80.dp)
                                )
                            } else {
                                Box(Modifier.size(54.dp, 80.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    g.title ?: g.pTitle,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    listOfNotNull(g.year, if (g.kind == "tv") "Serie" else "Película").joinToString(" · "),
                                    color = Color(0xFF9AA5B1),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "${Repo.files.count { it.groupKey == g.key }} vídeo(s)",
                                    color = Color(0xFF3D6DFF),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun PantallaDetalle(group: Group, onVolver: () -> Unit, onReproducir: (List<MediaFile>, Int) -> Unit) {
        val scope = rememberCoroutineScope()
        val files = Repo.files.filter { it.groupKey == group.key }.sortedWith(
            compareBy({ it.season ?: 99 }, { it.episode ?: 99 }, { it.path })
        )
        var consulta by remember { mutableStateOf(group.pTitle) }
        var resultados by remember { mutableStateOf<List<Tmdb.Hit>>(emptyList()) }
        var mostrarBuscador by remember { mutableStateOf(false) }

        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onVolver) { Text("Volver") }
                Spacer(Modifier.width(12.dp))
                Text(group.title ?: group.pTitle, color = Color.White, style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Button(onClick = { mostrarBuscador = true }) { Text("Corregir") }
            }
            Text(group.overview ?: "", color = Color(0xFF9AA5B1), maxLines = 3,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                items(files, key = { it.path }) { f ->
                    Card(modifier = Modifier.fillMaxWidth().clickable {
                        onReproducir(files, files.indexOf(f).coerceAtLeast(0))
                    }) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                buildString {
                                    if (f.season != null) append("T${f.season}")
                                    if (f.episode != null) append("E${f.episode}")
                                    if (isNotEmpty()) append(" · ")
                                    append(f.epName ?: f.path.substringAfterLast('/'))
                                },
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!f.epOverview.isNullOrBlank()) {
                                Text(f.epOverview!!, color = Color(0xFF9AA5B1), maxLines = 2,
                                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        if (mostrarBuscador) {
            AlertDialog(
                onDismissRequest = { mostrarBuscador = false },
                title = { Text("Corregir identificación") },
                text = {
                    Column {
                        OutlinedTextField(value = consulta, onValueChange = { consulta = it }, label = { Text("Título") })
                        Button(onClick = {
                            scope.launch { resultados = Tmdb.search(Repo.apiKey, group.kind, consulta, group.pYear) }
                        }, modifier = Modifier.padding(top = 8.dp)) { Text("Buscar en TMDB") }
                        LazyColumn(Modifier.heightIn(max = 280.dp).fillMaxWidth()) {
                            items(resultados, key = { it.id }) { h ->
                                Text(
                                    "${h.title} (${h.year ?: "?"})",
                                    color = Color.White,
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        scope.launch { Repo.fix(group, h) }
                                        mostrarBuscador = false
                                    }.padding(10.dp)
                                )
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { mostrarBuscador = false }) { Text("Cerrar") } }
            )
        }
    }

    @Composable
    private fun PantallaAjustes(onVolver: () -> Unit) {
        var clave by remember { mutableStateOf(Repo.apiKey) }
        var ruta by remember { mutableStateOf("") }
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Button(onClick = onVolver) { Text("Volver") }
            Spacer(Modifier.height(16.dp))
            Text("Clave de TMDB", color = Color.White, style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = clave,
                onValueChange = { clave = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("API key o token Bearer") }
            )
            Button(onClick = { Repo.setKey(clave.trim()) }) { Text("Guardar clave") }
            Spacer(Modifier.height(24.dp))
            Text("Carpetas de vídeos", color = Color.White, style = MaterialTheme.typography.titleMedium)
            Text(
                "Ejemplo: /storage/emulated/0/Videos o /mnt/usb/Videos",
                color = Color(0xFF9AA5B1), style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(
                value = ruta,
                onValueChange = { ruta = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Ruta absoluta") }
            )
            Button(onClick = { if (ruta.isNotBlank()) { Repo.addFolder(ruta.trim()); ruta = "" } }) { Text("Añadir carpeta") }
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(Repo.folders, key = { it }) { f ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(f, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = { Repo.removeFolder(f) }) { Text("Quitar") }
                    }
                }
            }
        }
    }
}
