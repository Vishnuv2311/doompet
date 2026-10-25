package dev.vishnuv.realitycheck.onboarding

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

fun interface InstalledApps {
    fun isInstalled(packageName: String): Boolean
}

// Relies on QUERY_ALL_PACKAGES, which the app already declares for the App Limits list
class PackageManagerInstalledApps @Inject constructor(
    @ApplicationContext private val context: Context
) : InstalledApps {
    override fun isInstalled(packageName: String): Boolean =
        context.packageManager.getLaunchIntentForPackage(packageName) != null
}

@Module
@InstallIn(SingletonComponent::class)
abstract class InstalledAppsModule {
    @Binds
    abstract fun bindInstalledApps(impl: PackageManagerInstalledApps): InstalledApps
}
