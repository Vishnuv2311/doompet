package dev.vishnuv.realitycheck.limits

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.ZoneId
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class LimitsModule {
    @Binds
    abstract fun usageSource(impl: AndroidUsageSource): UsageSource

    companion object {
        @Provides
        @Singleton
        fun usageToday(source: UsageSource) = UsageToday(source) { ZoneId.systemDefault() }
    }
}
