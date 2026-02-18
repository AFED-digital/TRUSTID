package com.afeddigital.trustid.sample.di

import android.content.Context
import com.afeddigital.trustid.ml.DocumentDetector
import com.afeddigital.trustid.ml.FaceMatcher
import com.afeddigital.trustid.ml.QualityChecker
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDocumentDetector(@ApplicationContext context: Context): DocumentDetector {
        return DocumentDetector(context)
    }

    @Provides
    @Singleton
    fun provideQualityChecker(): QualityChecker {
        return QualityChecker()
    }

    @Provides
    @Singleton
    fun provideFaceMatcher(@ApplicationContext context: Context): FaceMatcher {
        return FaceMatcher(context)
    }
}
