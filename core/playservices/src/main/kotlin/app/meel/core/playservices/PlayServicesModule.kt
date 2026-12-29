package app.meel.core.playservices

import app.meel.core.sensors.ServiceLocation
import app.meel.core.sensors.StepLog
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface PlayServicesModule {
    @Binds
    fun serviceLocation(location: PlayLocation): ServiceLocation

    @Binds
    fun stepLog(log: PlayStepLog): StepLog
}
