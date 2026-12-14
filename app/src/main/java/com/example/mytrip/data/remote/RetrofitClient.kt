package com.example.mytrip.data.remote

import android.content.Context
import com.example.mytrip.BuildConfig
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {

    private const val PREF_NAME = "mytrip_prefs"
    private const val KEY_AUTH_TOKEN = "auth_jwt_token"

    private const val PHOTON_BASE_URL = "https://photon.komoot.io/"
    private const val NOMINATIM_BASE_URL = "https://nominatim.openstreetmap.org/"
    private const val WIKIPEDIA_VI_BASE_URL = "https://vi.wikipedia.org/"
    private const val WIKIMEDIA_COMMONS_BASE_URL = "https://commons.wikimedia.org/"
    private const val OSRM_BASE_URL = "https://router.project-osrm.org/"
    private const val USER_AGENT = "MyTripTravelPlanner/1.0 (Android)"

    @Volatile
    private var backendService: MyTripApiService? = null

    @Volatile
    private var photonService: PhotonApiService? = null

    @Volatile
    private var nominatimService: NominatimApiService? = null

    @Volatile
    private var wikipediaService: WikipediaApiService? = null

    @Volatile
    private var wikimediaCommonsService: WikimediaCommonsApiService? = null

    @Volatile
    private var osrmService: OsrmApiService? = null

    fun saveAuthToken(context: Context, token: String?) {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (token.isNullOrBlank()) {
            prefs.edit().remove(KEY_AUTH_TOKEN).apply()
        } else {
            prefs.edit().putString(KEY_AUTH_TOKEN, token).apply()
        }
    }

    fun getAuthToken(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_AUTH_TOKEN, null)
    }

    fun getBackendService(context: Context): MyTripApiService {
        return backendService ?: synchronized(this) {
            backendService ?: createBackendService(context.applicationContext).also {
                backendService = it
            }
        }
    }

    fun getPhotonService(): PhotonApiService {
        return photonService ?: synchronized(this) {
            photonService ?: createPublicRetrofit(PHOTON_BASE_URL)
                .create(PhotonApiService::class.java)
                .also { photonService = it }
        }
    }

    fun getNominatimService(): NominatimApiService {
        return nominatimService ?: synchronized(this) {
            nominatimService ?: createPublicRetrofit(NOMINATIM_BASE_URL)
                .create(NominatimApiService::class.java)
                .also { nominatimService = it }
        }
    }

    fun getWikipediaService(): WikipediaApiService {
        return wikipediaService ?: synchronized(this) {
            wikipediaService ?: createPublicRetrofit(WIKIPEDIA_VI_BASE_URL)
                .create(WikipediaApiService::class.java)
                .also { wikipediaService = it }
        }
    }

    fun getWikimediaCommonsService(): WikimediaCommonsApiService {
        return wikimediaCommonsService ?: synchronized(this) {
            wikimediaCommonsService ?: createPublicRetrofit(WIKIMEDIA_COMMONS_BASE_URL)
                .create(WikimediaCommonsApiService::class.java)
                .also { wikimediaCommonsService = it }
        }
    }

    fun getOsrmService(): OsrmApiService {
        return osrmService ?: synchronized(this) {
            osrmService ?: createPublicRetrofit(OSRM_BASE_URL)
                .create(OsrmApiService::class.java)
                .also { osrmService = it }
        }
    }

    private fun createBackendService(appContext: Context): MyTripApiService {
        val authInterceptor = Interceptor { chain ->
            val token = getAuthToken(appContext)
            val requestBuilder = chain.request().newBuilder()
            if (!token.isNullOrBlank()) {
                requestBuilder.addHeader("Authorization", "Bearer $token")
            }
            chain.proceed(requestBuilder.build())
        }

        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(logging)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()

        val baseUrl = BuildConfig.API_BASE_URL.let {
            if (it.endsWith("/")) it else "$it/"
        }

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(MyTripApiService::class.java)
    }

    private fun createPublicRetrofit(baseUrl: String): Retrofit {
        val uaInterceptor = Interceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "vi,en;q=0.8")
                .build()
            chain.proceed(req)
        }

        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(uaInterceptor)
            .addInterceptor(logging)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }
}
