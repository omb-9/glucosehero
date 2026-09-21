package com.omb9.glucosehero.di

import com.omb9.glucosehero.crisis.AndroidSosLocationSource
import com.omb9.glucosehero.crisis.SosLocationSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SosLocationModule {

    @Binds
    @Singleton
    abstract fun bindSosLocationSource(
        impl: AndroidSosLocationSource,
    ): SosLocationSource
}
