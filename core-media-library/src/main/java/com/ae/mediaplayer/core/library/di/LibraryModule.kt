package com.ae.mediaplayer.core.library.di

import android.content.Context
import androidx.room.Room
import com.ae.mediaplayer.core.library.db.AeLibraryDatabase
import com.ae.mediaplayer.core.library.db.PlaybackHistoryDao
import com.ae.mediaplayer.core.library.db.PlaylistDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object LibraryModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AeLibraryDatabase =
        Room.databaseBuilder(
            context,
            AeLibraryDatabase::class.java,
            "ae_media_library.db"
        ).fallbackToDestructiveMigration().build()

    @Provides
    fun provideHistoryDao(db: AeLibraryDatabase): PlaybackHistoryDao = db.playbackHistoryDao()

    @Provides
    fun providePlaylistDao(db: AeLibraryDatabase): PlaylistDao = db.playlistDao()
}
