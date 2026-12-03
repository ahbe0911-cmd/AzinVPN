// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.data

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides @Singleton fun database(@ApplicationContext context: Context): AzinDatabase =
        Room.databaseBuilder(context, AzinDatabase::class.java, "azin.db").build()
}
