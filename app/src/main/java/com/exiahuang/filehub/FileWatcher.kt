package com.exiahuang.filehub

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore

class FileWatcher(
    private val context: Context,
    private val getDirs: () -> List<String>,
    private val onChanged: () -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private val debounceMs = 1500L
    private val debounceRunnable = Runnable { onChanged() }

    private val observers = mutableListOf<FileObserver>()
    private var contentObserver: ContentObserver? = null

    fun start() {
        stop()
        startFileObservers()
        startContentObserver()
    }

    fun stop() {
        observers.forEach { it.stopWatching() }
        observers.clear()
        contentObserver?.let { context.contentResolver.unregisterContentObserver(it) }
        contentObserver = null
        handler.removeCallbacks(debounceRunnable)
    }

    private fun triggerDebounced() {
        handler.removeCallbacks(debounceRunnable)
        handler.postDelayed(debounceRunnable, debounceMs)
    }

    private fun startFileObservers() {
        val mask = FileObserver.CREATE or FileObserver.DELETE or
                FileObserver.MOVED_FROM or FileObserver.MOVED_TO or FileObserver.MODIFY

        for (dir in getDirs()) {
            val obs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // API 29+: recursive flag supported
                object : FileObserver(java.io.File(dir), mask) {
                    override fun onEvent(event: Int, path: String?) = triggerDebounced()
                }
            } else {
                @Suppress("DEPRECATION")
                object : FileObserver(dir, mask) {
                    override fun onEvent(event: Int, path: String?) = triggerDebounced()
                }
            }
            obs.startWatching()
            observers.add(obs)
        }
    }

    private fun startContentObserver() {
        val obs = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) = triggerDebounced()
        }
        context.contentResolver.registerContentObserver(
            MediaStore.Files.getContentUri("external"),
            true,
            obs
        )
        contentObserver = obs
    }
}
