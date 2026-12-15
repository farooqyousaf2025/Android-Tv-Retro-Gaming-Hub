package com.couchretro.hub

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.couchretro.hub.ui.app.AppViewModel
import com.couchretro.hub.ui.app.CouchRetroApp
import com.couchretro.hub.ui.theme.CouchRetroTheme

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels {
        AppViewModel.factory((application as CouchRetroApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CouchRetroTheme {
                CouchRetroApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshEmulators()
        viewModel.refreshFolderAccess()
        viewModel.refreshInstalledApps()
    }
}
