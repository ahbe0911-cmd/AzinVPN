package org.azin.vpn.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import org.azin.vpn.domain.RoutingDefaults

@Module
@InstallIn(SingletonComponent::class)
object PolicyModule {
    @Provides @Singleton
    fun provideRoutingDefaults(): RoutingDefaults = RoutingDefaults()
}
