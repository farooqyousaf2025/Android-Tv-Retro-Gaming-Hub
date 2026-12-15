package com.couchretro.hub.ui.freegames
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.couchretro.hub.data.remote.GameDownloadEvent
import com.couchretro.hub.data.remote.VerifiedGameCatalog
import com.couchretro.hub.data.remote.VerifiedGameDownloader
import com.couchretro.hub.ui.common.launchSaf
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private data class GameSource(
    val name: String,
    val description: String,
    val url: String,
    val integration: String,
    val note: String,
)

private val sources = listOf(
    GameSource(
        name = "PDROMS",
        description = "Homebrew releases and freeware for classic consoles and handhelds.",
        url = "https://pdroms.de/",
        integration = "Source directory",
        note = "PDROMS says its downloads include free software and author-authorized former commercial releases, but also warns that some fan games may lack explicit rights-holder permission. Each individual title needs a rights check. Automated RSS/news republishing is not permitted without written consent.",
    ),
    GameSource(
        name = "Libretro",
        description = "Open-source emulator ecosystem, core documentation, and sample content references.",
        url = "https://docs.libretro.com/",
        integration = "Documentation and content references",
        note = "Libretro is not a general-purpose ROM download store. Core and content licenses differ; some cores are explicitly non-commercial. CouchRetro must not treat all Libretro content as redistributable.",
    ),
    GameSource(
        name = "Nostalgia Lab",
        description = "Retro game metadata, search, and databases. Bring your own legally obtained game files.",
        url = "https://search.nostalgialab.org/",
        integration = "Metadata discovery",
        note = "Nostalgia Lab states it does not host or distribute ROM/BIOS files. Its API requires a user-generated API key. It is therefore a metadata source, not a direct ROM download provider.",
    ),
    GameSource(
        name = "itch.io",
        description = "Indie and retro-style games published by independent developers.",
        url = "https://itch.io/games/free",
        integration = "Developer-published game discovery",
        note = "Free price does not automatically grant redistribution rights. Each developer's license and distribution terms must be checked. API access and download permissions depend on itch.io's platform rules.",
    ),
)

@Composable
fun FreeGamesScreen(
    onBack: () -> Unit,
    onAddDownloadedFolder: (Uri) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler(onBack = onBack)
    val entryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(6) {
            withFrameNanos { }
            if (runCatching { entryFocus.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }
    val downloader = remember { VerifiedGameDownloader(context.applicationContext) }
    var selectedSource by remember { mutableStateOf<GameSource?>(null) }
    var openError by remember { mutableStateOf(false) }
    var destinationTreeUri by remember { mutableStateOf<Uri?>(null) }
    var downloadStatus by remember { mutableStateOf("No approved releases are currently published in the catalogue.") }
    var downloading by remember { mutableStateOf(false) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            destinationTreeUri = uri
            downloadStatus = "Download folder selected. It will be added to your library after a verified game is downloaded."
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xFF101522)).padding(horizontal = 28.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Free Games Library", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Discover homebrew, freeware and indie games with clear licensing.",
                    color = Color(0xFFADB8C8), fontSize = 14.sp,
                )
            }
            Button(onClick = onBack, modifier = Modifier.focusRequester(entryFocus)) { Text("Back") }
        }

        Text(
            "No game files are bundled with CouchRetro. Only individual releases with verified redistribution rights and a checked binary checksum can be downloaded.",
            color = Color(0xFFFFD38A),
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().background(Color(0xFF292318), RoundedCornerShape(10.dp)).padding(12.dp),
        )

        Column(
            modifier = Modifier.fillMaxWidth().background(Color(0xFF1B2433), RoundedCornerShape(12.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Download destination", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                destinationTreeUri?.let { "Selected folder: ${it.lastPathSegment ?: it}" } ?: "Choose a folder where verified game files may be saved.",
                color = Color(0xFFD0D7E2), fontSize = 13.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = {
                    folderPicker.launchSaf(destinationTreeUri) {
                        downloadStatus = "No system file picker is available on this device."
                    }
                }) { Text("Choose folder") }
                Button(
                    onClick = { destinationTreeUri = null; downloadStatus = "Choose a folder before downloading." },
                    enabled = destinationTreeUri != null && !downloading,
                ) { Text("Clear folder") }
                if (downloading) {
                    Button(onClick = { downloadJob?.cancel() }) { Text("Cancel download") }
                }
            }
            Text(downloadStatus, color = Color(0xFF8EC5FF), fontSize = 12.sp)
        }

        Column(
            modifier = Modifier.fillMaxWidth().background(Color(0xFF1B2433), RoundedCornerShape(12.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Approved releases", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "The catalogue is intentionally empty until specific game binaries have documented redistribution permission, a reviewed HTTPS host, and a verified SHA-256 checksum. A free listing or emulator licence is not enough.",
                color = Color(0xFFD0D7E2), fontSize = 13.sp,
            )
            Text("${VerifiedGameCatalog.releases.size} verified releases available", color = Color(0xFFFFD38A), fontSize = 13.sp)
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(VerifiedGameCatalog.releases, key = { it.id }) { release ->
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .background(Color(0xFF1B2433), RoundedCornerShape(14.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(release.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(release.platform, color = Color(0xFFD0D7E2), fontSize = 13.sp)
                    Text("Developer: ${release.developerName}", color = Color(0xFFD0D7E2), fontSize = 12.sp)
                    Text("Official source: ${release.sourcePageUrl}", color = Color(0xFF8EC5FF), fontSize = 11.sp)
                    Text("Licence: ${release.licenseName}", color = Color(0xFF8EC5FF), fontSize = 12.sp)
                    Text("Rights evidence: ${release.licenseEvidenceUrl}", color = Color(0xFF8EC5FF), fontSize = 11.sp)
                    Text("Reviewed: ${release.reviewedOn} by ${release.reviewedBy}", color = Color(0xFFADB8C8), fontSize = 11.sp)
                    Button(
                        enabled = !downloading && destinationTreeUri != null,
                        onClick = {
                            val folderUri = destinationTreeUri ?: return@Button
                            downloading = true
                            downloadStatus = "Starting ${release.title}…"
                            downloadJob = scope.launch {
                                try {
                                    downloader.download(release, folderUri).collect { event ->
                                        when (event) {
                                            is GameDownloadEvent.Progress -> {
                                                val total = event.totalBytes?.let { " / $it bytes" } ?: " bytes"
                                                downloadStatus = "Downloaded ${event.bytesDownloaded}$total"
                                            }
                                            is GameDownloadEvent.Failed -> {
                                                downloadStatus = "${event.reason} You can retry after correcting the issue."
                                            }
                                            is GameDownloadEvent.Complete -> {
                                                downloadStatus = "${event.fileName} verified (SHA-256) and saved. Adding folder to your CouchRetro library…"
                                                onAddDownloadedFolder(folderUri)
                                            }
                                        }
                                    }
                                } catch (cancelled: CancellationException) {
                                    downloadStatus = "Download cancelled. Any incomplete temporary file is cleaned up."
                                    throw cancelled
                                } finally {
                                    downloading = false
                                    downloadJob = null
                                }
                            }
                        },
                    ) { Text(if (downloading) "Downloading…" else "Download and verify") }
                }
            }
            items(sources, key = { it.name }) { source ->
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .background(Color(0xFF1B2433), RoundedCornerShape(14.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(source.name, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(source.description, color = Color(0xFFD0D7E2), fontSize = 13.sp)
                    Text(source.integration, color = Color(0xFF8EC5FF), fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source.url)))
                            } catch (_: Exception) {
                                openError = true
                            }
                        }) { Text("Open source") }
                        Button(onClick = { selectedSource = source }) { Text("Licensing details") }
                    }
                }
            }
        }
    }

    selectedSource?.let { source ->
        Dialog(onDismissRequest = { selectedSource = null }) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .background(Color(0xFF202B3B), RoundedCornerShape(16.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(source.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(source.note, color = Color(0xFFD0D7E2), fontSize = 14.sp)
                Button(onClick = { selectedSource = null }) { Text("Close") }
            }
        }
    }
    if (openError) {
        Dialog(onDismissRequest = { openError = false }) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .background(Color(0xFF202B3B), RoundedCornerShape(16.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Cannot open source", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("No compatible browser is available on this device.", color = Color(0xFFD0D7E2))
                Button(onClick = { openError = false }) { Text("OK") }
            }
        }
    }
}
