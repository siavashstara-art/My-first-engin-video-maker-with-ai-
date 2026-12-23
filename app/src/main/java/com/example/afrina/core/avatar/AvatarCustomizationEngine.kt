package com.example.afrina.core.avatar

import android.content.Context
import com.example.afrina.core.model.AfrinaPersona
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AvatarRepresentationKind {
    HUMAN_PHOTOREALISTIC,
    CARTOON_STYLIZED,
}

enum class AvatarAnimationState(val labelEn: String, val labelFa: String) {
    IDLE("Idle", "ایستاده آرام"),
    STANDING("Standing", "ایستاده رسمی"),
    WALKING("Walking", "راه‌رفتن"),
    SITTING("Sitting", "نشسته"),
    WAVING("Waving", "سلام و دست تکان دادن"),
    MODELING_POSE("Modeling Pose", "ژست مدلینگ"),
}

enum class ClothingCategory {
    TRADITIONAL,
    MODERN,
    FORMAL,
    CASUAL,
    SPORTSWEAR,
    CEREMONIAL,
    IRANIAN_REGIONAL,
    INTERNATIONAL,
    MODEST_AND_HIJAB,
    SWIMWEAR,
}

enum class AccessoryKind(val labelEn: String, val labelFa: String) {
    SHOES_AND_BOOTS("Shoes & Boots", "کفش و بوت"),
    WATCHES_AND_JEWELRY("Watches & Jewelry", "ساعت و جواهرات"),
    EARRINGS_NECKLACE("Earrings & Necklace", "گوشواره و گردنبند"),
    SUNGLASSES_AND_OPTICAL("Glasses & Shades", "عینک آفتابی و طبی"),
    CROWN_TIARA_HEADBAND("Crown / Tiara / Band", "تاج و هدبند"),
    GULF_VEIL_MASK("Veil / Masquerade Mask", "نقاب خلیجی / بالماسکه"),
    PIERCING("Facial & Body Piercings", "پیرسینگ صورت و بدن"),
    DECORATIVE_ACCESSORY("Decorative Accessory", "اکسسوری تزئینی"),
    TEMPORARY_TATTOO("Temporary Tattoo", "تاتو موقت"),
}

enum class PiercingLocation(val labelEn: String, val labelFa: String) {
    LIP("Lip", "لب"),
    CHEEK("Cheek", "گونه"),
    EYEBROW("Eyebrow", "ابرو"),
    NOSE("Nose / Septum", "بینی"),
    EAR_HELIX("Ear / Helix", "گوش"),
    NAVEL("Navel", "ناف"),
    CUSTOM("Other Spot", "سایر نقاط"),
}

enum class EnvironmentSceneKind(
    val labelEn: String,
    val labelFa: String,
    val skyColorRgb: Int,
    val floorColorRgb: Int,
    val lightColorRgb: Int,
) {
    STUDIO("Studio", "استودیو", 0x161B26, 0x283040, 0xFFF5E8),
    OFFICE("Office", "دفتر کار", 0x1E2634, 0x353D4B, 0xF5F7FA),
    HOME("Home", "منزل", 0x261F1B, 0x4A3A2E, 0xFFE8CC),
    GYM("Gym", "باشگاه ورزشی", 0x151A1E, 0x2C353D, 0xE3F2FD),
    BEAUTY_SALON("Beauty Salon", "سالن زیبایی", 0x2B1E28, 0x4A3342, 0xFFD6E7),
    CLASSROOM("Classroom", "کلاس آموزشی", 0x1C2722, 0x36473E, 0xFFF9E6),
    BEACH("Beach", "ساحل و دریا", 0x1A5276, 0xD4B483, 0xFFF2CC),
    URBAN_STREET("Urban Street", "محیط شهری", 0x1C2029, 0x383C47, 0xDCE6F2),
    FILM_LOCATION("Film Set", "لوکیشن فیلم‌برداری", 0x121218, 0x2A222E, 0xFFD9B3),
}

enum class SkinTonePreset(val labelEn: String, val labelFa: String, val colorRgb: Int) {
    NATURAL_FAIR("Natural Fair", "روشن طبیعی", 0xF5D0B8),
    WARM_OLIVE("Warm Olive", "گندمی گرم", 0xE0B18E),
    GOLDEN_TAN("Golden Tan", "برنزه طلایی", 0xC88F65),
    RICH_BRONZE("Rich Bronze", "برنز عمیق", 0x9C6442),
    DEEP_ESPRESSO("Deep Espresso", "تیره طبیعی", 0x613B28),
}

enum class HairStylePreset(val labelEn: String, val labelFa: String) {
    EXECUTIVE_BOB("Executive Cut", "مدل رسمی"),
    LONG_FLOWING("Long Flowing", "بلند موج‌دار"),
    SLEEK_UPDO("Sleek Updo", "شینیون شیک"),
    ATHLETIC_FADE("Athletic Fade", "فید ورزشی"),
    CLASSIC_TAPER("Classic Taper", "کلاسیک مردانه"),
    CURLY_VOLUME("Curly Volume", "فر حجیم"),
}

enum class HairColorPreset(val labelEn: String, val labelFa: String, val colorRgb: Int) {
    JET_BLACK("Jet Black", "مشکی پرکلاغی", 0x1B1B1F),
    ESPRESSO_BROWN("Espresso Brown", "قهوه‌ای تیره", 0x3B2820),
    WARM_CHESTNUT("Warm Chestnut", "بلوطی گرم", 0x6A3B28),
    GOLDEN_BLONDE("Golden Blonde", "بلوند طلایی", 0xC9A05B),
    AUBURN_COPPER("Auburn Copper", "مسی", 0x8F3A26),
    SILVER_PLATINUM("Silver Platinum", "نقره‌ای پلاتینه", 0xC8CDD4),
}

enum class BeardStylePreset(val labelEn: String, val labelFa: String) {
    CLEAN_SHAVEN("Clean Shaven", "بدون ریش"),
    DESIGNER_STUBBLE("Designer Stubble", "ته‌ریش مرتب"),
    SHORT_BOXED("Short Boxed Beard", "ریش کوتاه مرتب"),
    FULL_GROOMED("Full Groomed", "ریش کامل"),
}

enum class MakeupStylePreset(val labelEn: String, val labelFa: String) {
    NATURAL_DEWY("Natural Dewy", "طبیعی و ملایم"),
    CLASSIC_EDITORIAL("Classic Editorial", "کلاسیک مجلسی"),
    WARM_GLAM("Warm Glam", "گلم گرم"),
    SOFT_ROSE("Soft Rose", "رز ملایم"),
}

enum class EyeLensColorPreset(val labelEn: String, val labelFa: String, val colorRgb: Int) {
    NATURAL_BROWN("Natural Brown", "قهوه‌ای طبیعی", 0x3D2618),
    HONEY_AMBER("Honey Amber", "عسلی کهربایی", 0x9C6B24),
    EMERALD_GREEN("Emerald Green", "سبز زمردی", 0x1E6B47),
    OCEAN_BLUE("Ocean Blue", "آبی اقیانوسی", 0x2266A8),
    SMOKE_GREY("Smoke Grey", "طوسی دودی", 0x6E7885),
    AMETHYST_VIOLET("Amethyst Violet", "بنفش یاقوتی", 0x6C4296),
}

data class BodyProportionsConfig(
    val heightCm: Int,
    val buildType: String,
    val shoulderWidthFactor: Double,
    val bustOrChestFactor: Double,
    val waistFactor: Double,
    val hipsFactor: Double,
    val muscleToneFactor: Double,
)

data class WardrobeItem(
    val itemId: String,
    val nameEn: String,
    val nameFa: String,
    val category: ClothingCategory,
    val description: String,
    val primaryColorRgb: Int,
    val accentColorRgb: Int,
    val targetPersonas: Set<AfrinaPersona> = setOf(AfrinaPersona.NAFAS, AfrinaPersona.AVA, AfrinaPersona.RADIN),
)

data class AppearancePreset(
    val presetId: String,
    val persona: AfrinaPersona,
    val presetName: String,
    val state: AvatarCustomizationState,
    val savedAtEpochMs: Long,
)

data class AvatarCustomizationState(
    val persona: AfrinaPersona,
    val modelAssetPath: String,
    val representationKind: AvatarRepresentationKind = AvatarRepresentationKind.HUMAN_PHOTOREALISTIC,
    val animationState: AvatarAnimationState = AvatarAnimationState.IDLE,
    val skinTone: SkinTonePreset = SkinTonePreset.WARM_OLIVE,
    val eyeLensColor: EyeLensColorPreset = EyeLensColorPreset.NATURAL_BROWN,
    val hairStyle: HairStylePreset = HairStylePreset.EXECUTIVE_BOB,
    val hairColor: HairColorPreset = HairColorPreset.ESPRESSO_BROWN,
    val beardStyle: BeardStylePreset = BeardStylePreset.CLEAN_SHAVEN,
    val makeupStyle: MakeupStylePreset = MakeupStylePreset.NATURAL_DEWY,
    val bodyProportions: BodyProportionsConfig,
    val currentOutfit: WardrobeItem,
    val customGalleryOutfitUri: String? = null,
    val activeAccessories: Set<AccessoryKind> = emptySet(),
    val activePiercings: Set<PiercingLocation> = emptySet(),
    val customPiercingNotes: List<String> = emptyList(),
    val activeTattoos: List<String> = emptyList(),
    val faceBlurEnabled: Boolean = false,
    val facePixelationEnabled: Boolean = false,
    val activeEnvironment: EnvironmentSceneKind = EnvironmentSceneKind.STUDIO,
    val faceIdentityPreserved: Boolean = true,
)

interface AvatarPersistenceStore {
    fun loadStatesJson(): String?
    fun saveStatesJson(json: String)
}

class InMemoryAvatarPersistenceStore : AvatarPersistenceStore {
    private var stored: String? = null
    override fun loadStatesJson(): String? = stored
    override fun saveStatesJson(json: String) {
        stored = json
    }
}

class SharedPrefsAvatarPersistenceStore(context: Context) : AvatarPersistenceStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    override fun loadStatesJson(): String? = prefs.getString(KEY_STATES_JSON, null)
    override fun saveStatesJson(json: String) {
        prefs.edit().putString(KEY_STATES_JSON, json).commit()
    }

    private companion object {
        const val PREFS_NAME = "afrina_avatar_customization_prefs"
        const val KEY_STATES_JSON = "avatar_states_v1"
    }
}

class AvatarCustomizationEngine(
    private val persistenceStore: AvatarPersistenceStore = InMemoryAvatarPersistenceStore(),
) {
    constructor(context: Context) : this(SharedPrefsAvatarPersistenceStore(context))

    val availableWardrobe: List<WardrobeItem> = listOf(
        WardrobeItem(
            itemId = "nafas-exec-1",
            nameEn = "Executive Blazer Suit",
            nameFa = "کت‌وشلوار رسمی اجرایی",
            category = ClothingCategory.FORMAL,
            description = "Structured executive engineering formalwear",
            primaryColorRgb = 0x1E2D3E,
            accentColorRgb = 0xC99E67,
            targetPersonas = setOf(AfrinaPersona.NAFAS, AfrinaPersona.RADIN, AfrinaPersona.AVA),
        ),
        WardrobeItem(
            itemId = "ava-fashion-1",
            nameEn = "Haute Couture Editorial",
            nameFa = "مد روز اوت‌کوتور",
            category = ClothingCategory.MODERN,
            description = "Tailored runway editorial dress & jacket",
            primaryColorRgb = 0x7A2848,
            accentColorRgb = 0xE6C280,
            targetPersonas = setOf(AfrinaPersona.AVA, AfrinaPersona.NAFAS),
        ),
        WardrobeItem(
            itemId = "radin-ath-1",
            nameEn = "Athletic Pro Gear",
            nameFa = "لباس ورزشی تخصصی",
            category = ClothingCategory.SPORTSWEAR,
            description = "Fitted athletic compression & performance wear",
            primaryColorRgb = 0x263238,
            accentColorRgb = 0x2E7D32,
            targetPersonas = setOf(AfrinaPersona.RADIN, AfrinaPersona.AVA),
        ),
        WardrobeItem(
            itemId = "w-kurdi",
            nameEn = "Iranian Kurdi Traditional",
            nameFa = "لباس محلی کردی",
            category = ClothingCategory.IRANIAN_REGIONAL,
            description = "Authentic Iranian Kurdish regional attire",
            primaryColorRgb = 0x194D46,
            accentColorRgb = 0xD4AF37,
        ),
        WardrobeItem(
            itemId = "w-bakhtiari",
            nameEn = "Bakhtiari Regional Attire",
            nameFa = "لباس سنتی بختیاری",
            category = ClothingCategory.IRANIAN_REGIONAL,
            description = "Traditional Bakhtiari tunic and sash",
            primaryColorRgb = 0x3D2B1F,
            accentColorRgb = 0xC89D54,
        ),
        WardrobeItem(
            itemId = "w-balochi",
            nameEn = "Balochi Embroidered Wear",
            nameFa = "لباس سوزن‌دوزی بلوچی",
            category = ClothingCategory.IRANIAN_REGIONAL,
            description = "Hand-embroidered Iranian Balochi heritage garment",
            primaryColorRgb = 0x6E2027,
            accentColorRgb = 0xF0C45C,
        ),
        WardrobeItem(
            itemId = "w-ceremonial",
            nameEn = "Royal Ceremonial Ensemble",
            nameFa = "لباس تشریفاتی مجلسی",
            category = ClothingCategory.CEREMONIAL,
            description = "Gala & ceremonial couture ensemble",
            primaryColorRgb = 0x2C1B47,
            accentColorRgb = 0xE5C158,
        ),
        WardrobeItem(
            itemId = "w-casual",
            nameEn = "Urban Smart Casual",
            nameFa = "استایل کژوال شهری",
            category = ClothingCategory.CASUAL,
            description = "Relaxed contemporary smart-casual outfit",
            primaryColorRgb = 0x394E66,
            accentColorRgb = 0xD8CFC2,
        ),
        WardrobeItem(
            itemId = "w-swimwear",
            nameEn = "Professional Swimwear",
            nameFa = "مایو حرفه‌ای",
            category = ClothingCategory.SWIMWEAR,
            description = "Athletic professional swimwear",
            primaryColorRgb = 0x1A5276,
            accentColorRgb = 0x5DADE2,
            targetPersonas = setOf(AfrinaPersona.NAFAS, AfrinaPersona.AVA, AfrinaPersona.RADIN),
        ),
        WardrobeItem(
            itemId = "w-abaya",
            nameEn = "Classic Abaya",
            nameFa = "عبایه کلاسیک",
            category = ClothingCategory.MODEST_AND_HIJAB,
            description = "Elegant modest abaya",
            primaryColorRgb = 0x111116,
            accentColorRgb = 0xD4AF37,
            targetPersonas = setOf(AfrinaPersona.NAFAS, AfrinaPersona.AVA, AfrinaPersona.RADIN),
        ),
        WardrobeItem(
            itemId = "w-burqa",
            nameEn = "Burqa Ensemble",
            nameFa = "برقع و پوشش سنتی",
            category = ClothingCategory.MODEST_AND_HIJAB,
            description = "Traditional burqa and veil ensemble",
            primaryColorRgb = 0x221E1F,
            accentColorRgb = 0xC99E67,
            targetPersonas = setOf(AfrinaPersona.NAFAS, AfrinaPersona.AVA, AfrinaPersona.RADIN),
        ),
        WardrobeItem(
            itemId = "w-manto-hijab",
            nameEn = "Modern Manto and Hijab",
            nameFa = "مانتو و حجاب مدرن",
            category = ClothingCategory.MODEST_AND_HIJAB,
            description = "Contemporary Iranian manto and coordinated hijab",
            primaryColorRgb = 0x2C3E50,
            accentColorRgb = 0x1ABC9C,
            targetPersonas = setOf(AfrinaPersona.NAFAS, AfrinaPersona.AVA, AfrinaPersona.RADIN),
        ),
    )

    private val personaStates = mutableMapOf<AfrinaPersona, AvatarCustomizationState>()
    private val savedPresets = mutableMapOf<AfrinaPersona, MutableList<AppearancePreset>>()

    private val _statesFlow = MutableStateFlow<Map<AfrinaPersona, AvatarCustomizationState>>(emptyMap())
    val statesFlow: StateFlow<Map<AfrinaPersona, AvatarCustomizationState>> = _statesFlow.asStateFlow()

    init {
        resetDefaults()
        hydrateFromStorage()
    }

    private fun defaultStateFor(persona: AfrinaPersona): AvatarCustomizationState = when (persona) {
        AfrinaPersona.NAFAS -> AvatarCustomizationState(
            persona = AfrinaPersona.NAFAS,
            modelAssetPath = "avatars/test_reference_avatar.glb",
            skinTone = SkinTonePreset.WARM_OLIVE,
            hairStyle = HairStylePreset.EXECUTIVE_BOB,
            hairColor = HairColorPreset.ESPRESSO_BROWN,
            beardStyle = BeardStylePreset.CLEAN_SHAVEN,
            makeupStyle = MakeupStylePreset.CLASSIC_EDITORIAL,
            bodyProportions = BodyProportionsConfig(
                heightCm = 172,
                buildType = "Executive Poised",
                shoulderWidthFactor = 0.96,
                bustOrChestFactor = 1.00,
                waistFactor = 0.86,
                hipsFactor = 1.02,
                muscleToneFactor = 0.65,
            ),
            currentOutfit = availableWardrobe.first { it.itemId == "nafas-exec-1" },
            activeAccessories = setOf(AccessoryKind.WATCHES_AND_JEWELRY, AccessoryKind.SHOES_AND_BOOTS),
            activeEnvironment = EnvironmentSceneKind.OFFICE,
        )

        AfrinaPersona.AVA -> AvatarCustomizationState(
            persona = AfrinaPersona.AVA,
            modelAssetPath = "avatars/test_reference_avatar.glb",
            skinTone = SkinTonePreset.NATURAL_FAIR,
            hairStyle = HairStylePreset.LONG_FLOWING,
            hairColor = HairColorPreset.WARM_CHESTNUT,
            beardStyle = BeardStylePreset.CLEAN_SHAVEN,
            makeupStyle = MakeupStylePreset.WARM_GLAM,
            bodyProportions = BodyProportionsConfig(
                heightCm = 177,
                buildType = "Hourglass Tall",
                shoulderWidthFactor = 0.94,
                bustOrChestFactor = 1.12,
                waistFactor = 0.78,
                hipsFactor = 1.18,
                muscleToneFactor = 0.62,
            ),
            currentOutfit = availableWardrobe.first { it.itemId == "ava-fashion-1" },
            activeAccessories = setOf(AccessoryKind.WATCHES_AND_JEWELRY, AccessoryKind.SHOES_AND_BOOTS),
            activeEnvironment = EnvironmentSceneKind.STUDIO,
        )

        AfrinaPersona.RADIN -> AvatarCustomizationState(
            persona = AfrinaPersona.RADIN,
            modelAssetPath = "avatars/test_reference_avatar.glb",
            skinTone = SkinTonePreset.GOLDEN_TAN,
            hairStyle = HairStylePreset.ATHLETIC_FADE,
            hairColor = HairColorPreset.JET_BLACK,
            beardStyle = BeardStylePreset.DESIGNER_STUBBLE,
            makeupStyle = MakeupStylePreset.NATURAL_DEWY,
            bodyProportions = BodyProportionsConfig(
                heightCm = 187,
                buildType = "Athletic Muscular",
                shoulderWidthFactor = 1.24,
                bustOrChestFactor = 1.28,
                waistFactor = 0.88,
                hipsFactor = 0.98,
                muscleToneFactor = 0.92,
            ),
            currentOutfit = availableWardrobe.first { it.itemId == "radin-ath-1" },
            activeAccessories = setOf(AccessoryKind.WATCHES_AND_JEWELRY, AccessoryKind.SHOES_AND_BOOTS),
            activeEnvironment = EnvironmentSceneKind.GYM,
        )

        else -> AvatarCustomizationState(
            persona = persona,
            modelAssetPath = "avatars/test_reference_avatar.glb",
            bodyProportions = BodyProportionsConfig(175, "Standard", 1.0, 1.0, 0.95, 1.0, 0.6),
            currentOutfit = availableWardrobe.first(),
        )
    }

    private fun resetDefaults() {
        listOf(AfrinaPersona.NAFAS, AfrinaPersona.AVA, AfrinaPersona.RADIN).forEach { persona ->
            personaStates[persona] = defaultStateFor(persona)
            savedPresets.getOrPut(persona) { mutableListOf() }
        }
        _statesFlow.value = personaStates.toMap()
    }

    fun getState(persona: AfrinaPersona): AvatarCustomizationState? = personaStates[persona]

    fun getAllThreeStates(): List<AvatarCustomizationState> = listOfNotNull(
        personaStates[AfrinaPersona.NAFAS],
        personaStates[AfrinaPersona.AVA],
        personaStates[AfrinaPersona.RADIN],
    )

    fun wardrobeFor(persona: AfrinaPersona): List<WardrobeItem> =
        availableWardrobe.filter { persona in it.targetPersonas }

    fun updateState(
        persona: AfrinaPersona,
        updater: (AvatarCustomizationState) -> AvatarCustomizationState,
    ): AvatarCustomizationState? {
        val current = personaStates[persona] ?: return null
        val updated = updater(current).copy(persona = persona, faceIdentityPreserved = true)
        personaStates[persona] = updated
        _statesFlow.value = personaStates.toMap()
        persistToStorage()
        return updated
    }

    fun setRepresentation(persona: AfrinaPersona, kind: AvatarRepresentationKind): AvatarCustomizationState? =
        updateState(persona) { it.copy(representationKind = kind) }

    fun setAnimationState(persona: AfrinaPersona, animationState: AvatarAnimationState): AvatarCustomizationState? =
        updateState(persona) { it.copy(animationState = animationState) }

    fun setOutfit(persona: AfrinaPersona, outfit: WardrobeItem): AvatarCustomizationState? =
        updateState(persona) { it.copy(currentOutfit = outfit) }

    fun setSkinTone(persona: AfrinaPersona, skinTone: SkinTonePreset): AvatarCustomizationState? =
        updateState(persona) { it.copy(skinTone = skinTone) }

    fun setEyeLensColor(persona: AfrinaPersona, lensColor: EyeLensColorPreset): AvatarCustomizationState? =
        updateState(persona) { it.copy(eyeLensColor = lensColor) }

    /**
     * Automatically harmonizes skin tone warmth & contrast with the currently worn outfit's palette.
     */
    fun matchSkinToneToOutfit(persona: AfrinaPersona): AvatarCustomizationState? =
        updateState(persona) { state ->
            val rgb = state.currentOutfit.primaryColorRgb
            val r = (rgb shr 16) and 0xFF
            val g = (rgb shr 8) and 0xFF
            val b = rgb and 0xFF
            val matchedTone = when {
                r > b + 35 && r > 90 -> SkinTonePreset.GOLDEN_TAN
                g > r && g >= b -> SkinTonePreset.WARM_OLIVE
                b > r + 20 -> SkinTonePreset.NATURAL_FAIR
                r + g + b < 180 -> SkinTonePreset.RICH_BRONZE
                else -> SkinTonePreset.WARM_OLIVE
            }
            state.copy(skinTone = matchedTone)
        }

    fun buildFashionPosterPrompt(persona: AfrinaPersona): String {
        val state = personaStates[persona] ?: return ""
        val accText = if (state.activeAccessories.isEmpty()) {
            "minimal styling"
        } else {
            state.activeAccessories.joinToString(", ") { it.labelEn }
        }
        val piercingParts = state.activePiercings.map { it.labelEn } + state.customPiercingNotes
        val piercingText = if (piercingParts.isEmpty()) "" else ", piercings: ${piercingParts.joinToString(", ")}"
        val tattooText = if (state.activeTattoos.isEmpty()) "" else ", temporary tattoos: ${state.activeTattoos.joinToString(", ")}"
        val outfitText = if (!state.customGalleryOutfitUri.isNullOrBlank()) {
            "custom gallery outfit reference paired with ${state.currentOutfit.nameEn}"
        } else {
            "${state.currentOutfit.nameEn} (${state.currentOutfit.description})"
        }
        return "Photorealistic studio editorial fashion poster featuring ${state.persona.name}, " +
            "skin tone ${state.skinTone.labelEn}, ${state.eyeLensColor.labelEn} eye lenses, " +
            "${state.hairStyle.labelEn} hair in ${state.hairColor.labelEn}, ${state.makeupStyle.labelEn} makeup, " +
            "wearing $outfitText, " +
            "accessories: $accText$piercingText$tattooText, in a ${state.activeEnvironment.labelEn} setting, " +
            "sharp commercial lighting, consistent facial identity"
    }

    fun buildCommercialDirectorPlan(
        persona: AfrinaPersona,
        brandOrProjectName: String,
    ): String {
        val state = personaStates[persona] ?: return ""
        val cleanBrand = brandOrProjectName.trim().ifBlank { "برند اختصاصی آفرینا" }
        val accessoriesFa = if (state.activeAccessories.isEmpty()) {
            "استایل ساده"
        } else {
            state.activeAccessories.joinToString("، ") { it.labelFa }
        }
        val piercingPartsFa = state.activePiercings.map { it.labelFa } + state.customPiercingNotes
        val piercingFa = if (piercingPartsFa.isEmpty()) "بدون پیرسینگ" else piercingPartsFa.joinToString("، ")
        val tattooFa = if (state.activeTattoos.isEmpty()) "بدون تاتو" else state.activeTattoos.joinToString("، ")
        val outfitFa = if (!state.customGalleryOutfitUri.isNullOrBlank()) {
            "لباس انتخابی از گالری + ${state.currentOutfit.nameFa}"
        } else {
            state.currentOutfit.nameFa
        }
        return buildString {
            appendLine("🎬 سناریو و دکوپاژ کارگردانی تبلیغ ($cleanBrand):")
            appendLine("• مجری آواتار: ${state.persona.name} | پوست: ${state.skinTone.labelFa} | لنز چشم: ${state.eyeLensColor.labelFa}")
            appendLine("• مو و آرایش: ${state.hairStyle.labelFa} (${state.hairColor.labelFa}) | پوشش: $outfitFa")
            appendLine("• اکسسوری و جزئیات: $accessoriesFa | پیرسینگ: $piercingFa | تاتو: $tattooFa | صحنه: ${state.activeEnvironment.labelFa}")
            appendLine("۱) پلان افتتاحیه (۰ تا ۵ ثانیه — کلوزآپ چهره و لنز چشم): «به دنیای حرفه‌ای $cleanBrand خوش آمدید...»")
            appendLine("۲) پلان میانی (۵ تا ۲۰ ثانیه — نمای تمام‌قد و حرکت ${state.animationState.labelFa}): نمایش محصول/خدمت در فضای ${state.activeEnvironment.labelFa} با نورپردازی استودیویی.")
            appendLine("۳) پلان پایانی و CTA (۲۰ تا ۳۰ ثانیه): دعوت به سفارش فوری و اتصال مستقیم به ربات فروش تلگرام و درگاه برند.")
        }
    }

    fun setHair(persona: AfrinaPersona, style: HairStylePreset, color: HairColorPreset): AvatarCustomizationState? =
        updateState(persona) { it.copy(hairStyle = style, hairColor = color) }

    fun setBeardStyle(persona: AfrinaPersona, beard: BeardStylePreset): AvatarCustomizationState? =
        updateState(persona) { it.copy(beardStyle = beard) }

    fun setMakeupStyle(persona: AfrinaPersona, makeup: MakeupStylePreset): AvatarCustomizationState? =
        updateState(persona) { it.copy(makeupStyle = makeup) }

    fun setBodyProportions(persona: AfrinaPersona, proportions: BodyProportionsConfig): AvatarCustomizationState? =
        updateState(persona) {
            it.copy(
                bodyProportions = proportions.copy(
                    heightCm = proportions.heightCm.coerceIn(150, 210),
                    shoulderWidthFactor = proportions.shoulderWidthFactor.coerceIn(0.75, 1.45),
                    bustOrChestFactor = proportions.bustOrChestFactor.coerceIn(0.75, 1.45),
                    waistFactor = proportions.waistFactor.coerceIn(0.65, 1.35),
                    hipsFactor = proportions.hipsFactor.coerceIn(0.75, 1.45),
                    muscleToneFactor = proportions.muscleToneFactor.coerceIn(0.2, 1.0),
                )
            )
        }

    fun toggleAccessory(persona: AfrinaPersona, accessory: AccessoryKind): AvatarCustomizationState? =
        updateState(persona) { state ->
            val updatedSet = if (accessory in state.activeAccessories) {
                state.activeAccessories - accessory
            } else {
                state.activeAccessories + accessory
            }
            state.copy(activeAccessories = updatedSet)
        }

    fun addTattoo(persona: AfrinaPersona, tattooLabel: String): AvatarCustomizationState? {
        val clean = tattooLabel.trim()
        if (clean.isBlank()) return getState(persona)
        return updateState(persona) { state ->
            state.copy(
                activeAccessories = state.activeAccessories + AccessoryKind.TEMPORARY_TATTOO,
                activeTattoos = (state.activeTattoos + clean).distinct(),
            )
        }
    }

    fun removeTattoo(persona: AfrinaPersona, tattooLabel: String): AvatarCustomizationState? =
        updateState(persona) { state ->
            val next = state.activeTattoos.filterNot { it == tattooLabel }
            val nextAccessories = if (next.isEmpty()) state.activeAccessories - AccessoryKind.TEMPORARY_TATTOO else state.activeAccessories
            state.copy(activeTattoos = next, activeAccessories = nextAccessories)
        }

    fun setCustomGalleryOutfit(persona: AfrinaPersona, uriString: String?): AvatarCustomizationState? =
        updateState(persona) { it.copy(customGalleryOutfitUri = uriString?.takeIf { u -> u.isNotBlank() }) }

    fun togglePiercing(persona: AfrinaPersona, location: PiercingLocation): AvatarCustomizationState? =
        updateState(persona) { state ->
            val nextPiercings = if (location in state.activePiercings) {
                state.activePiercings - location
            } else {
                state.activePiercings + location
            }
            val nextAccessories = if (nextPiercings.isEmpty() && state.customPiercingNotes.isEmpty()) {
                state.activeAccessories - AccessoryKind.PIERCING
            } else {
                state.activeAccessories + AccessoryKind.PIERCING
            }
            state.copy(activePiercings = nextPiercings, activeAccessories = nextAccessories)
        }

    fun addCustomPiercingNote(persona: AfrinaPersona, note: String): AvatarCustomizationState? {
        val clean = note.trim()
        if (clean.isBlank()) return getState(persona)
        return updateState(persona) { state ->
            state.copy(
                activeAccessories = state.activeAccessories + AccessoryKind.PIERCING,
                customPiercingNotes = (state.customPiercingNotes + clean).distinct(),
            )
        }
    }

    fun removeCustomPiercingNote(persona: AfrinaPersona, note: String): AvatarCustomizationState? =
        updateState(persona) { state ->
            val nextNotes = state.customPiercingNotes.filterNot { it == note }
            val nextAccessories = if (nextNotes.isEmpty() && state.activePiercings.isEmpty()) {
                state.activeAccessories - AccessoryKind.PIERCING
            } else {
                state.activeAccessories
            }
            state.copy(customPiercingNotes = nextNotes, activeAccessories = nextAccessories)
        }

    fun setPrivacyEffects(persona: AfrinaPersona, blur: Boolean, pixelate: Boolean): AvatarCustomizationState? =
        updateState(persona) { it.copy(faceBlurEnabled = blur, facePixelationEnabled = pixelate) }

    fun setEnvironment(persona: AfrinaPersona, env: EnvironmentSceneKind): AvatarCustomizationState? =
        updateState(persona) { it.copy(activeEnvironment = env) }

    fun savePreset(persona: AfrinaPersona, presetName: String): AppearancePreset? {
        val current = personaStates[persona] ?: return null
        val cleanName = presetName.trim().ifBlank { "Preset ${(savedPresets[persona]?.size ?: 0) + 1}" }
        val preset = AppearancePreset(
            presetId = "preset-${persona.name.lowercase()}-${System.currentTimeMillis()}",
            persona = persona,
            presetName = cleanName,
            state = current,
            savedAtEpochMs = System.currentTimeMillis(),
        )
        savedPresets.getOrPut(persona) { mutableListOf() }.add(0, preset)
        persistToStorage()
        return preset
    }

    fun getPresets(persona: AfrinaPersona): List<AppearancePreset> =
        savedPresets[persona]?.toList().orEmpty()

    fun applyPreset(persona: AfrinaPersona, presetId: String): AvatarCustomizationState? {
        val preset = savedPresets[persona]?.firstOrNull { it.presetId == presetId } ?: return null
        personaStates[persona] = preset.state.copy(persona = persona, faceIdentityPreserved = true)
        _statesFlow.value = personaStates.toMap()
        persistToStorage()
        return personaStates[persona]
    }

    private fun persistToStorage() {
        val dto = AvatarStoreSnapshotJson(
            states = personaStates.mapKeys { it.key.name }.mapValues { (_, s) -> s.toJsonDto() },
            presets = savedPresets.mapKeys { it.key.name }.mapValues { (_, list) ->
                list.map { p ->
                    AppearancePresetJson(
                        presetId = p.presetId,
                        presetName = p.presetName,
                        savedAtEpochMs = p.savedAtEpochMs,
                        state = p.state.toJsonDto(),
                    )
                }
            },
        )
        persistenceStore.saveStatesJson(snapshotAdapter.toJson(dto))
    }

    private fun hydrateFromStorage() {
        val raw = persistenceStore.loadStatesJson() ?: return
        runCatching {
            val dto = snapshotAdapter.fromJson(raw) ?: return
            listOf(AfrinaPersona.NAFAS, AfrinaPersona.AVA, AfrinaPersona.RADIN).forEach { persona ->
                dto.states[persona.name]?.let { sDto ->
                    personaStates[persona] = dtoToState(persona, sDto)
                }
                dto.presets[persona.name]?.let { pList ->
                    savedPresets[persona] = pList.map { pDto ->
                        AppearancePreset(
                            presetId = pDto.presetId,
                            persona = persona,
                            presetName = pDto.presetName,
                            state = dtoToState(persona, pDto.state),
                            savedAtEpochMs = pDto.savedAtEpochMs,
                        )
                    }.toMutableList()
                }
            }
            _statesFlow.value = personaStates.toMap()
        }
    }

    private fun AvatarCustomizationState.toJsonDto() = AvatarStateJson(
        modelAssetPath = modelAssetPath,
        representationKind = representationKind.name,
        animationState = animationState.name,
        skinTone = skinTone.name,
        eyeLensColor = eyeLensColor.name,
        hairStyle = hairStyle.name,
        hairColor = hairColor.name,
        beardStyle = beardStyle.name,
        makeupStyle = makeupStyle.name,
        outfitId = currentOutfit.itemId,
        customGalleryOutfitUri = customGalleryOutfitUri,
        faceBlurEnabled = faceBlurEnabled,
        facePixelationEnabled = facePixelationEnabled,
        activeEnvironment = activeEnvironment.name,
        bodyProportions = BodyProportionsJson(
            heightCm = bodyProportions.heightCm,
            buildType = bodyProportions.buildType,
            shoulderWidthFactor = bodyProportions.shoulderWidthFactor,
            bustOrChestFactor = bodyProportions.bustOrChestFactor,
            waistFactor = bodyProportions.waistFactor,
            hipsFactor = bodyProportions.hipsFactor,
            muscleToneFactor = bodyProportions.muscleToneFactor,
        ),
        activeAccessories = activeAccessories.map { it.name },
        activePiercings = activePiercings.map { it.name },
        customPiercingNotes = customPiercingNotes,
        activeTattoos = activeTattoos,
    )

    private fun dtoToState(persona: AfrinaPersona, dto: AvatarStateJson): AvatarCustomizationState {
        val base = defaultStateFor(persona)
        val bp = dto.bodyProportions?.let {
            BodyProportionsConfig(
                heightCm = it.heightCm,
                buildType = it.buildType,
                shoulderWidthFactor = it.shoulderWidthFactor,
                bustOrChestFactor = it.bustOrChestFactor,
                waistFactor = it.waistFactor,
                hipsFactor = it.hipsFactor,
                muscleToneFactor = it.muscleToneFactor,
            )
        } ?: base.bodyProportions
        val accSet = dto.activeAccessories.mapNotNull { name ->
            runCatching { AccessoryKind.valueOf(name) }.getOrNull()
        }.toSet()
        val piercingSet = dto.activePiercings.mapNotNull { name ->
            runCatching { PiercingLocation.valueOf(name) }.getOrNull()
        }.toSet()
        val outfit = availableWardrobe.firstOrNull { it.itemId == dto.outfitId } ?: base.currentOutfit

        return base.copy(
            modelAssetPath = dto.modelAssetPath.ifBlank { base.modelAssetPath },
            representationKind = runCatching { AvatarRepresentationKind.valueOf(dto.representationKind) }.getOrDefault(base.representationKind),
            animationState = runCatching { AvatarAnimationState.valueOf(dto.animationState) }.getOrDefault(base.animationState),
            skinTone = runCatching { SkinTonePreset.valueOf(dto.skinTone) }.getOrDefault(base.skinTone),
            eyeLensColor = runCatching { EyeLensColorPreset.valueOf(dto.eyeLensColor) }.getOrDefault(base.eyeLensColor),
            hairStyle = runCatching { HairStylePreset.valueOf(dto.hairStyle) }.getOrDefault(base.hairStyle),
            hairColor = runCatching { HairColorPreset.valueOf(dto.hairColor) }.getOrDefault(base.hairColor),
            beardStyle = runCatching { BeardStylePreset.valueOf(dto.beardStyle) }.getOrDefault(base.beardStyle),
            makeupStyle = runCatching { MakeupStylePreset.valueOf(dto.makeupStyle) }.getOrDefault(base.makeupStyle),
            bodyProportions = bp,
            currentOutfit = outfit,
            customGalleryOutfitUri = dto.customGalleryOutfitUri,
            activeAccessories = accSet,
            activePiercings = piercingSet,
            customPiercingNotes = dto.customPiercingNotes,
            activeTattoos = dto.activeTattoos,
            faceBlurEnabled = dto.faceBlurEnabled,
            facePixelationEnabled = dto.facePixelationEnabled,
            activeEnvironment = runCatching { EnvironmentSceneKind.valueOf(dto.activeEnvironment) }.getOrDefault(base.activeEnvironment),
            faceIdentityPreserved = true,
        )
    }

    private companion object {
        private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        private val snapshotAdapter = moshi.adapter(AvatarStoreSnapshotJson::class.java)
    }
}

@JsonClass(generateAdapter = true)
internal data class AvatarStoreSnapshotJson(
    val states: Map<String, AvatarStateJson> = emptyMap(),
    val presets: Map<String, List<AppearancePresetJson>> = emptyMap(),
)

@JsonClass(generateAdapter = true)
internal data class AppearancePresetJson(
    val presetId: String,
    val presetName: String,
    val savedAtEpochMs: Long = 0L,
    val state: AvatarStateJson,
)

@JsonClass(generateAdapter = true)
internal data class AvatarStateJson(
    val modelAssetPath: String = "",
    val representationKind: String = "",
    val animationState: String = "",
    val skinTone: String = "",
    val eyeLensColor: String = "",
    val hairStyle: String = "",
    val hairColor: String = "",
    val beardStyle: String = "",
    val makeupStyle: String = "",
    val outfitId: String = "",
    val customGalleryOutfitUri: String? = null,
    val faceBlurEnabled: Boolean = false,
    val facePixelationEnabled: Boolean = false,
    val activeEnvironment: String = "",
    val bodyProportions: BodyProportionsJson? = null,
    val activeAccessories: List<String> = emptyList(),
    val activePiercings: List<String> = emptyList(),
    val customPiercingNotes: List<String> = emptyList(),
    val activeTattoos: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
internal data class BodyProportionsJson(
    val heightCm: Int,
    val buildType: String,
    val shoulderWidthFactor: Double,
    val bustOrChestFactor: Double,
    val waistFactor: Double,
    val hipsFactor: Double,
    val muscleToneFactor: Double,
)
