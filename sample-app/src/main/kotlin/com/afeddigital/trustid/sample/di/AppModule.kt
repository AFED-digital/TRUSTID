package com.afeddigital.trustid.sample.di

import android.content.Context
import com.afeddigital.trustid.ml.DocumentDetector
import com.afeddigital.trustid.ml.QualityChecker
import com.afeddigital.trustid.ml.face.FaceEmbeddingExtractor
import com.afeddigital.trustid.ml.face.FaceMatcher
import com.afeddigital.trustid.ml.face.MyKadFaceExtractor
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
    fun provideFaceEmbeddingExtractor(@ApplicationContext context: Context): FaceEmbeddingExtractor {
        return FaceEmbeddingExtractor(context)
    }

    @Provides
    @Singleton
    fun provideMyKadFaceExtractor(): MyKadFaceExtractor {
        return MyKadFaceExtractor()
    }

    @Provides
    @Singleton
    fun provideFaceMatcher(
        faceEmbeddingExtractor: FaceEmbeddingExtractor,
        myKadFaceExtractor: MyKadFaceExtractor
    ): FaceMatcher {
        return FaceMatcher(faceEmbeddingExtractor, myKadFaceExtractor)
    }
}
