package com.nemi.tv

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.nemi.tv.data.VideoFile
import com.nemi.tv.ui.HomeScreen
import com.nemi.tv.ui.NemiTheme
import com.nemi.tv.ui.PermissionScreen

class MainActivity : ComponentActivity() {

    private val vm: LibraryViewModel by viewModels()
    private var runtimeOk by mutableStateOf(false)
    private var allFilesOk by mutableStateOf(false)
    private var skipAllFiles by mutableStateOf(false)

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            updateAccess(); if (runtimeOk) requestAccess()
        }

    /** Pendrive conectado / removido → reescaneia. */
    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { vm.refresh(delayMs = 1500) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LibraryViewModel.tmdbApiKey = "4b798ce2202e25abb868d3bec8c60faa"
        updateAccess()
        setContent {
            NemiTheme {
                val ui by vm.state.collectAsState()
                if (runtimeOk && (allFilesOk || skipAllFiles)) {
                    HomeScreen(
                        state = ui,
                        onPlay = ::play,
                        onRefresh = { vm.refresh() },
                        onSelectTab = vm::selectTab,
                        onSearchQueryChange = vm::setSearchQuery,
                        onLinkYouTube = vm::linkMovieToYouTube,
                        onPlayYouTube = ::playYouTube
                    )
                } else {
                    PermissionScreen(runtimeOk, packageName, ::requestAccess) { skipAllFiles = true; vm.refresh() }
                }
            }
        }
        if (!runtimeOk || !allFilesOk) requestAccess() // pede permissões ao abrir
    }

    override fun onStart() {
        super.onStart()
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED); addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_REMOVED); addAction(Intent.ACTION_MEDIA_EJECT)
            addDataScheme("file")
        }
        ContextCompat.registerReceiver(this, usbReceiver, f, ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onStop() { super.onStop(); unregisterReceiver(usbReceiver) }

    override fun onResume() {
        super.onResume()
        updateAccess()
        if (runtimeOk && (allFilesOk || skipAllFiles)) vm.sync()
    }

    // ---------- permissões ----------
    private fun runtimePerms() =
        if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

    private fun updateAccess() {
        runtimeOk = runtimePerms().all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        allFilesOk = Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()
    }

    private fun requestAccess() {
        updateAccess()
        if (!runtimeOk) { permLauncher.launch(runtimePerms()); return }
        if (!allFilesOk) openAllFilesSettings()
    }

    private fun openAllFilesSettings() {
        val uri = Uri.parse("package:$packageName")
        val tries = listOf(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, uri),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        )
        for (i in tries) {
            try { startActivity(i); return } catch (_: Exception) { }
        }
        Toast.makeText(this, "Conceda pelo ADB: appops set $packageName MANAGE_EXTERNAL_STORAGE allow", Toast.LENGTH_LONG).show()
    }

    // ---------- player ----------
    private fun play(list: List<VideoFile>, index: Int) {
        startActivity(
            Intent(this, PlayerActivity::class.java)
                .putStringArrayListExtra(PlayerActivity.EXTRA_PATHS, ArrayList(list.map { it.path }))
                .putExtra(PlayerActivity.EXTRA_INDEX, index)
        )
    }

    private fun playYouTube(videoId: String, title: String) {
        val watchUri = Uri.parse("https://www.youtube.com/watch?v=$videoId")
        val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$videoId"))
        try {
            startActivity(appIntent)
        } catch (_: Exception) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, watchUri))
            } catch (_: Exception) {
                Toast.makeText(this, "Não foi possível abrir: $title", Toast.LENGTH_SHORT).show()
            }
        }
    }
}