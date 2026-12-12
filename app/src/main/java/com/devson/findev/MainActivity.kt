package com.devson.findev

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.devson.findev.data.FileRepository
import com.devson.findev.ui.FinDevApp
import com.devson.findev.ui.theme.FinDevTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var repository: FileRepository
    private var hasStorageAccessState by mutableStateOf(false)
    private var hasInitialIndexed = false

    private val manageStorageLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshStorageStateAndIndex()
    }

    private val legacyStorageLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasStorageAccessState = granted
        if (granted) refreshStorageStateAndIndex()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        repository = FileRepository(applicationContext)
        hasStorageAccessState = checkStorageAccess()

        setContent {
            FinDevTheme {
                FinDevApp(
                    repository = repository,
                    hasStorageAccess = hasStorageAccessState,
                    onRequestStorageAccess = { requestStoragePermissions() }
                )
            }
        }

        if (hasStorageAccessState) {
            refreshStorageStateAndIndex()
        } else {
            requestStoragePermissions()
        }
    }

    override fun onResume() {
        super.onResume()
        val granted = checkStorageAccess()
        hasStorageAccessState = granted
        if (granted && !hasInitialIndexed) {
            refreshStorageStateAndIndex()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        repository.stopWatching()
    }

    private fun refreshStorageStateAndIndex() {
        val granted = checkStorageAccess()
        hasStorageAccessState = granted
        if (!granted) return
        repository.startWatching()
        if (!hasInitialIndexed) {
            hasInitialIndexed = true
            lifecycleScope.launch {
                repository.rebuildIndex()
            }
        }
    }

    private fun checkStorageAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestStoragePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                manageStorageLauncher.launch(intent)
            }
        } else {
            val perm = Manifest.permission.READ_EXTERNAL_STORAGE
            if (ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED) {
                legacyStorageLauncher.launch(perm)
            }
        }
    }
}
