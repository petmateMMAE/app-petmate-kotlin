package mx.petmate.app.data.classifier

import kotlin.math.roundToInt
import mx.petmate.app.domain.model.BreedSuggestion
import mx.petmate.app.domain.model.PetSpecies

/**
 * Lectura de la salida de EfficientNet-Lite0 (spec 018, T-004): de sus 1000 clases de ImageNet solo cuentan
 * las razas, 118 de perro y 3 de gato (persa, siames y mau egipcio). Kotlin puro para probarlo en la JVM.
 */
object BreedOutputs {
    val DOG_CLASSES = 151..268
    val CAT_CLASSES = 283..285

    /** Cuantos nombres espera `breed_model_names`: primero los perros y despues los gatos. */
    val NAME_COUNT = DOG_CLASSES.count() + CAT_CLASSES.count()

    private const val MEAN = 127f
    private const val STD = 128f
    private const val BYTE_MAX = 255

    /** Byte de entrada para un canal 0..255, segun la normalizacion y la cuantizacion que declara el modelo. */
    fun quantize(channel: Int, scale: Float, zeroPoint: Int): Byte =
        (((channel - MEAN) / STD) / scale + zeroPoint).roundToInt().coerceIn(0, BYTE_MAX).toByte()

    /**
     * Razas con alguna probabilidad, solo las de [species] si ya se sabe. [probability] recibe el indice de
     * clase; [names] va en el orden de [DOG_CLASSES] seguido de [CAT_CLASSES].
     */
    fun breeds(names: List<String>, species: PetSpecies?, probability: (Int) -> Float): List<BreedSuggestion> {
        require(names.size == NAME_COUNT) { "Se esperaban $NAME_COUNT nombres de raza" }
        val classes = DOG_CLASSES.toList() + CAT_CLASSES.toList()
        return classes.mapIndexedNotNull { position, index ->
            val isDog = index in DOG_CLASSES
            val wanted = species == null || isDog == (species == PetSpecies.Dog)
            val confidence = if (wanted) probability(index).coerceIn(0f, 1f) else 0f
            if (confidence > 0f) BreedSuggestion(names[position], confidence) else null
        }
    }
}
