package com.couchretro.hub.ui.freegames

import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.couchretro.hub.R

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
fun FreeGamesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var selectedSource by remember { mutableStateOf<GameSource?>(null) }
    var openError by remember { mutableStateOf(false) }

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
            Button(onClick = onBack) { Text("Back") }
        }

        Text(
            "No game files are bundled with CouchRetro. Direct downloads will be enabled only for individual releases with a verified redistribution license and a checked download source.",
            color = Color(0xFFFFD38A),
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().background(Color(0xFF292318), RoundedCornerShape(10.dp)).padding(12.dp),
        )

        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
