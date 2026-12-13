package com.devson.findev

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class FileWatcher(
    private val context: Context,
    private val getDirs: () -> List<String>,
    private val onIncrementalChanges: (upserts: List<String>, removals: List<String>) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private val debounceMs = 1500L
    private val pendingUpserts = ConcurrentHashMap.newKeySet<String>()
    private val pendingRemovals = ConcurrentHashMap.newKeySet<String>()
    private var lastMediaScanSec = System.currentTimeMillis() / 1000L

    private val flushRunnable = Runnable {
        val upserts = pendingUpserts.toList()
        val removals = pendingRemovals.toList()
        pendingUpserts.clear()
        pendingRemovals.clear()
        if (upserts.isNotEmpty() || removals.isNotEmpty()) {
            onIncrementalChanges(upserts, removals)
        }
    }

    private val observers = mutableListOf<FileObserver>()
    private var contentObserver: ContentObserver? = null

    fun start() {
        stop()
        lastMediaScanSec = System.currentTimeMillis() / 1000L
        startFileObservers()
        startContentObserver()
    }

    fun stop() {
        observers.forEach { it.stopWatching() }
        observers.clear()
        contentObserver?.let { context.contentResolver.unregisterContentObserver(it) }
        contentObserver = null
        handler.removeCallbacks(flushRunnable)
        pendingUpserts.clear()
        pendingRemovals.clear()
    }

    private fun scheduleFlush() {
        handler.removeCallbacks(flushRunnable)
        handler.postDelayed(flushRunnable, debounceMs)
    }

    private fun startFileObservers() {
        val mask = FileObserver.CREATE or FileObserver.DELETE or
            FileObserver.MOVED_FROM or FileObserver.MOVED_TO or FileObserver.MODIFY

        for (dir in getDirs()) {
            val baseDir = dir.trimEnd('/')
            val obs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                object : FileObserver(File(dir), mask) {
                    override fun onEvent(event: Int, path: String?) {
                        handleFileEvent(event, baseDir, path)
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                object : FileObserver(dir, mask) {
                    override fun onEvent(event: Int, path: String?) {
                        handleFileEvent(event, baseDir, path)
                    }
                }
            }
            obs.startWatching()
            observers.add(obs)
        }
    }

    private fun handleFileEvent(event: Int, baseDir: String, relativePath: String?) {
        if (relativePath.isNullOrBlank()) return
        val fullPath = "$baseDir/$relativePath"
        val masked = event and FileObserver.ALL_EVENTS
        if (masked == FileObserver.DELETE || masked == FileObserver.MOVED_FROM) {
            pendingUpserts.remove(fullPath)
            pendingRemovals.add(fullPath)
        } else {
            pendingRemovals.remove(fullPath)
            pendingUpserts.add(fullPath)
        }
        scheduleFlush()
    }

    private fun startContentObserver() {
        val obs = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                collectRecentMediaChanges()
            }
        }
        context.contentResolver.registerContentObserver(
            MediaStore.Files.getContentUri("external"),
            true,
            obs
        )
        contentObserver = obs
    }

    private fun collectRecentMediaChanges() {
        val nowSec = System.currentTimeMillis() / 1000L
        val sinceSec = (lastMediaScanSec - 2L).coerceAtLeast(0L)
        lastMediaScanSec = nowSec

        runCatching {
            val projection = arrayOf(MediaStore.Files.FileColumns.DATA)
            val selection = "${MediaStore.Files.FileColumns.DATE_MODIFIED} >= ?"
            val args = arrayOf(sinceSec.toString())
            context.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                projection,
                selection,
                args,
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                if (dataCol >= 0) {
                    var count = 0
                    while (cursor.moveToNext() && count < 100) {
                        val filePath = cursor.getString(dataCol)
                        if (!filePath.isNullOrBlank()) {
                            pendingUpserts.add(filePath)
                            count++
                        }
                    }
                }
            }
        }
        if (pendingUpserts.isNotEmpty() || pendingRemovals.isNotEmpty()) {
            scheduleFlush()
        }
    }
}
