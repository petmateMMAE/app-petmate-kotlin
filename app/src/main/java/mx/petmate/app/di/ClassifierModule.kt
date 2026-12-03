package mx.petmate.app.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import mx.petmate.app.data.classifier.BreedClassifierImpl
import mx.petmate.app.domain.classifier.BreedClassifier
import mx.petmate.app.domain.usecase.SuggestBreedUseCase

@Module
@InstallIn(SingletonComponent::class)
object ClassifierModule {

    // shortcut: umbral provisional mientras el equipo no responda Q-02; ajustar con fotos etiquetadas (T-009).
    private const val PROVISIONAL_THRESHOLD = 0.15f

    @Provides
    @Singleton
    fun provideBreedClassifier(impl: BreedClassifierImpl): BreedClassifier = impl

    @Provides
    fun provideSuggestBreed(classifier: BreedClassifier): SuggestBreedUseCase =
        SuggestBreedUseCase(classifier, PROVISIONAL_THRESHOLD)
}
