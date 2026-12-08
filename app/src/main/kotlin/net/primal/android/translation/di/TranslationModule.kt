package net.primal.android.translation.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import net.primal.android.translation.LibreTranslateProvider
import net.primal.android.translation.OnDeviceTranslationProvider
import net.primal.android.translation.TranslationProvider

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class OnDeviceProvider

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class LibreProvider

@Module
@InstallIn(SingletonComponent::class)
abstract class TranslationModule {

    @Binds
    @Singleton
    @OnDeviceProvider
    abstract fun bindOnDeviceProvider(provider: OnDeviceTranslationProvider): TranslationProvider

    @Binds
    @Singleton
    @LibreProvider
    abstract fun bindLibreProvider(provider: LibreTranslateProvider): TranslationProvider
}
