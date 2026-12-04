package mx.petmate.app.data.privacy

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import mx.petmate.app.core.coroutines.DefaultDispatcherProvider
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.time.Clock
import mx.petmate.app.data.business.BusinessCache
import mx.petmate.app.data.cache.CachePolicy
import mx.petmate.app.data.local.PetMateDatabase
import mx.petmate.app.data.remote.AuthApiService
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.BusinessApiService
import mx.petmate.app.data.repository.BusinessRepositoryImpl
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.model.User
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationVerdict
import mx.petmate.app.domain.repository.AuthRepository
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Retrofit

/**
 * Tras escanear y descartar la ficha no queda contenido clinico en el almacenamiento (spec 013, T-012, C-12).
 * Usa el repositorio real contra un servidor de mentira y revisa bases, preferencias, archivos y cache de la app.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ScanStorageInspectionTest {

    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Inject lateinit var store: SessionStore

    @Inject lateinit var auth: AuthRepository

    @Inject lateinit var database: PetMateDatabase

    private val markers = listOf("Esguince leve", "Cojea", "Drontal", "Rabia", "K7Q2M9XA")

    @Before
    fun setUp() {
        hilt.inject()
        store.clear()
        store.save(User("u1", "Vet", "vet@correo.com", isAffiliate = true, businessType = "veterinary"), "acc", "ref")
    }

    @After
    fun tearDown() {
        store.clear()
    }

    @Test
    fun despues_de_escanear_no_queda_nada_clinico_en_el_telefono() = runBlocking {
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
        val body = """{"statusCode":200,"message":"ok","data":{"petId":"p-1","photoUrl":null,"name":"Firulais",
            "species":"Perro","breed":"Mestizo","ageYears":6,"ageMonths":2,
            "allergies":[{"name":"Pollo","kind":"Allergy","notes":"Urticaria"}],
            "vaccines":[{"name":"Rabia","appliedOn":"2026-05-01"}],
            "dewormings":[{"product":"Drontal","type":"Internal","appliedOn":"2026-04-01"}],
            "weights":[{"measuredOn":"2026-05-01","kilograms":12.4}],
            "consultations":[{"id":"c-1","consultedOn":"2026-05-02","businessName":"Vet Luna","reason":"Cojea",
            "diagnosis":"Esguince leve","medications":[]}]}}"""
        // Sin red real: el cliente contesta la ficha desde memoria.
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val retrofit = Retrofit.Builder()
            .baseUrl("https://petmate.test/api/v1/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        val repository = BusinessRepositoryImpl(
            retrofit.create(BusinessApiService::class.java),
            AuthorizedCaller(retrofit.create(AuthApiService::class.java), store, auth),
            store,
            database.affiliationDraftDao(),
            json,
            DefaultDispatcherProvider(),
            BusinessCache(CachePolicy(Clock.SYSTEM), Clock.SYSTEM),
            AprobarTodo
        )

        val ficha = repository.resolveScan("K7Q2M9XA")
        assertTrue("la ficha debe llegar: $ficha", ficha is AppResult.Success)
        // "Cerrar la ficha" es soltar el estado: no hay nada que borrar porque nunca se guardo.

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close()
        val leaks = mutableListOf<String>()
        context.dataDir.walkTopDown().filter { it.isFile && it.length() < MAX_BYTES }.forEach { file ->
            val text = file.readBytes().toString(Charsets.ISO_8859_1)
            markers.filter { text.contains(it) }.forEach { leaks += "${file.relativeTo(context.dataDir)}: $it" }
        }
        assertTrue("quedo contenido clinico en el almacenamiento: $leaks", leaks.isEmpty())
        assertTrue(File(context.dataDir, "databases").exists())
        // C-13: el token del QR no sale en los registros del proceso (la app, en debug, escribe en logcat).
        val log = Runtime.getRuntime().exec(arrayOf("logcat", "-d")).inputStream.bufferedReader().readText()
        assertTrue("el token salio en logcat", !log.contains("K7Q2M9XA"))
    }

    private companion object {
        const val MAX_BYTES = 50_000_000L
    }

    private object AprobarTodo : ModerationGateway {
        override suspend fun moderateText(text: String) = ModerationVerdict.Approved
        override suspend fun moderateImage(bytes: ByteArray, mimeType: String) = ModerationVerdict.Approved
        override suspend fun moderateVideo(bytes: ByteArray, mimeType: String) = ModerationVerdict.Approved
    }
}
