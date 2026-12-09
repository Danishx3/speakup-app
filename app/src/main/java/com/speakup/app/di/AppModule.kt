package com.speakup.app.di

import android.content.Context
import androidx.room.Room
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.speakup.app.BuildConfig
import com.speakup.app.data.local.SpeakUpDatabase
import com.speakup.app.data.local.dao.LessonUnitDao
import com.speakup.app.data.local.dao.MistakeHistoryDao
import com.speakup.app.data.local.dao.ReviewCardDao
import com.speakup.app.data.local.dao.SessionReportDao
import com.speakup.app.data.remote.BackendAuthInterceptor
import com.speakup.app.data.remote.DynamicBackendUrlInterceptor
import com.speakup.app.data.remote.SpeakUpApiService
import com.speakup.app.data.remote.VoicePipelineRepositoryImpl
import com.speakup.app.data.repository.AuthRepositoryImpl
import com.speakup.app.data.repository.CurriculumRepositoryImpl
import com.speakup.app.data.repository.ProgressRepositoryImpl
import com.speakup.app.data.repository.ReviewRepositoryImpl
import com.speakup.app.data.repository.SessionRepositoryImpl
import com.speakup.app.data.repository.UserPreferencesRepositoryImpl
import com.speakup.app.domain.repository.AuthRepository
import com.speakup.app.domain.repository.CurriculumRepository
import com.speakup.app.domain.repository.ProgressRepository
import com.speakup.app.domain.repository.ReviewRepository
import com.speakup.app.domain.repository.SessionRepository
import com.speakup.app.domain.repository.UserPreferencesRepository
import com.speakup.app.domain.repository.VoicePipelineRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppProvideModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): SpeakUpDatabase {
        return Room.databaseBuilder(
            context,
            SpeakUpDatabase::class.java,
            "speakup.db"
        ).fallbackToDestructiveMigration(dropAllTables = false).build()
    }

    @Provides
    fun provideLessonUnitDao(db: SpeakUpDatabase): LessonUnitDao = db.lessonUnitDao()

    @Provides
    fun provideReviewCardDao(db: SpeakUpDatabase): ReviewCardDao = db.reviewCardDao()

    @Provides
    fun provideSessionReportDao(db: SpeakUpDatabase): SessionReportDao = db.sessionReportDao()

    @Provides
    fun provideMistakeHistoryDao(db: SpeakUpDatabase): MistakeHistoryDao = db.mistakeHistoryDao()

    @Provides
    @Singleton
    fun provideOkHttpClient(
        urlInterceptor: DynamicBackendUrlInterceptor,
        authInterceptor: BackendAuthInterceptor
    ): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC
            else HttpLoggingInterceptor.Level.NONE
        }
        return OkHttpClient.Builder()
            .addInterceptor(urlInterceptor)
            .addInterceptor(authInterceptor)
            .addInterceptor(logging)
            .connectTimeout(45, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, json: Json): Retrofit {
        return Retrofit.Builder()
            .baseUrl(BuildConfig.BACKEND_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    @Provides
    @Singleton
    fun provideSpeakUpApiService(retrofit: Retrofit): SpeakUpApiService {
        return retrofit.create(SpeakUpApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = FirebaseAuth.getInstance()

    @Provides
    @Singleton
    fun provideFirebaseFirestore(): FirebaseFirestore = FirebaseFirestore.getInstance()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindModule {

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindCurriculumRepository(impl: CurriculumRepositoryImpl): CurriculumRepository

    @Binds
    @Singleton
    abstract fun bindSessionRepository(impl: SessionRepositoryImpl): SessionRepository

    @Binds
    @Singleton
    abstract fun bindReviewRepository(impl: ReviewRepositoryImpl): ReviewRepository

    @Binds
    @Singleton
    abstract fun bindProgressRepository(impl: ProgressRepositoryImpl): ProgressRepository

    @Binds
    @Singleton
    abstract fun bindUserPreferencesRepository(impl: UserPreferencesRepositoryImpl): UserPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindVoicePipelineRepository(impl: VoicePipelineRepositoryImpl): VoicePipelineRepository
}
