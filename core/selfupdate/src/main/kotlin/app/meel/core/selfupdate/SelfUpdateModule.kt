package app.meel.core.selfupdate

import app.meel.core.update.AppUpdater
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface SelfUpdateModule {
    @Binds
    fun appUpdater(updater: Updater): AppUpdater
}
