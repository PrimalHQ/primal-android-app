package net.primal.android.translation.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import net.primal.android.translation.LibreTranslateProvider
import net.primal.android.translation.TranslationProvider

@Module
@InstallIn(SingletonComponent::class)
abstract class TranslationModule {

    @Binds
    @Singleton
    abstract fun bindTranslationProvider(provider: LibreTranslateProvider): TranslationProvider
}
