package com.gmscreen.satfinderpro

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore

data class LocalMediaItem(
    val id: Long,
    val title: String,
    val folderName: String,
    val uri: Uri,
    val durationMs: Long,
    val isVideo: Boolean
)

object LocalMediaRepository {
    fun loadAudioFiles(context: Context): List<LocalMediaItem> {
        val list = mutableListOf<LocalMediaItem>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Audio.Media.DURATION
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection, selection, null, "${MediaStore.Audio.Media.TITLE} ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val folderCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                list.add(
                    LocalMediaItem(
                        id = id,
                        title = cursor.getString(titleCol) ?: "Unknown Audio",
                        folderName = cursor.getString(folderCol) ?: "Music",
                        uri = uri,
                        durationMs = cursor.getLong(durCol),
                        isVideo = false
                    )
                )
            }
        }
        return list
    }

    fun loadVideoFiles(context: Context): List<LocalMediaItem> {
        val list = mutableListOf<LocalMediaItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DURATION
        )
        context.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection, null, null, "${MediaStore.Video.Media.TITLE} ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
            val folderCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                list.add(
                    LocalMediaItem(
                        id = id,
                        title = cursor.getString(titleCol) ?: "Unknown Video",
                        folderName = cursor.getString(folderCol) ?: "Videos",
                        uri = uri,
                        durationMs = cursor.getLong(durCol),
                        isVideo = true
                    )
                )
            }
        }
        return list
    }
}
