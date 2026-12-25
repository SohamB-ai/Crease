package com.crease.reader.di

import com.crease.reader.engine.tactile.AndroidDndPolicyGateway
import com.crease.reader.engine.tactile.DndPolicyGateway
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt bindings for tactile and Reading Sanctuary controllers.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class TactileModule {

    @Binds
    @Singleton
    abstract fun bindDndPolicyGateway(impl: AndroidDndPolicyGateway): DndPolicyGateway
}
