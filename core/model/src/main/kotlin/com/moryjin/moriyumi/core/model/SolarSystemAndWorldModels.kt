package com.moryjin.moriyumi.core.model

import kotlinx.serialization.Serializable
import kotlin.math.pow

/**
 * Moriyumi v7.0.0 «رين» (Ren) — Astronomical Solar System (Kepler's 3rd Law),
 * Real 3D Moons, Custom Resizable Planets, Offline Vector Continents, and World Country Directory.
 */
@Serializable
data class SolarMoonDef(
    val id: String,
    val nameAr: String,
    val subtitleAr: String,
    val primaryColorHex: String = "#CBD5E1",
    val orbitRadiusFactor: Float = 1.65f,
    val radiusFactor: Float = 0.24f,
    val speedFactor: Float = 1.8f,
    val phaseOffsetRad: Float = 0f,
)

@Serializable
data class SolarPlanetDef(
    val id: String,
    val nameAr: String,
    val subtitleAr: String,
    val primaryColorHex: String,
    val accentColorHex: String,
    val atmosphereHex: String,
    val baseRadiusFactor: Float,
    val orbitDistance: Float,
    val eccentricity: Float = 0.05f,
    val hasRings: Boolean = false,
    val ringColorHex: String = "#E5CFA3",
    val initialAngleRad: Float = 0f,
    val radiusScale: Float = 1f,
    val isCustom: Boolean = false,
    val isEarth: Boolean = false,
    val isSun: Boolean = false,
    val moons: List<SolarMoonDef> = emptyList(),
) {
    /**
     * Kepler's Third Law: orbital angular velocity scales proportionally to a^(-3/2),
     * so inner planets orbit realistically faster than outer gas & ice giants.
     */
    val keplerAngularSpeed: Float
        get() = if (isSun || orbitDistance <= 0.05f) 0f
        else (0.42 / orbitDistance.toDouble().coerceAtLeast(0.18).pow(1.5)).toFloat()

    val effectiveRadius: Float
        get() = (baseRadiusFactor * radiusScale).coerceIn(0.35f, 3.2f)
}

@Serializable
data class CustomPlanetRecord(
    val id: String,
    val nameAr: String,
    val subtitleAr: String = "كوكب مخصّص في مجرّتك",
    val primaryColorHex: String = "#7BE3FF",
    val accentColorHex: String = "#38BDF8",
    val atmosphereHex: String = "#7BE3FF",
    val radiusScale: Float = 1.0f,
    val orbitDistance: Float = 1.08f,
    val eccentricity: Float = 0.06f,
    val hasRings: Boolean = false,
    val moons: List<SolarMoonDef> = emptyList(),
    val isOverrideForDefault: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
)

object DefaultSolarSystem {
    const val EARTH_ID: String = "earth"
    const val SUN_ID: String = "sun"

    val PLANETS: List<SolarPlanetDef> = listOf(
        SolarPlanetDef(
            id = SUN_ID,
            nameAr = "الشمس",
            subtitleAr = "قلب المنظومة ومصدر الإشراق",
            primaryColorHex = "#FBBF24",
            accentColorHex = "#F97316",
            atmosphereHex = "#FDE68A",
            baseRadiusFactor = 1.55f,
            orbitDistance = 0f,
            eccentricity = 0f,
            isSun = true,
        ),
        SolarPlanetDef(
            id = "mercury",
            nameAr = "عطارد",
            subtitleAr = "أفكار خاطفة وملاحظات سريعة",
            primaryColorHex = "#9CA3AF",
            accentColorHex = "#6B7280",
            atmosphereHex = "#CBD5E1",
            baseRadiusFactor = 0.56f,
            orbitDistance = 0.24f,
            eccentricity = 0.14f,
            initialAngleRad = 0.4f,
        ),
        SolarPlanetDef(
            id = "venus",
            nameAr = "الزهرة",
            subtitleAr = "الجمال والفن والإلهام الأدبي",
            primaryColorHex = "#EAB308",
            accentColorHex = "#D97706",
            atmosphereHex = "#FDE047",
            baseRadiusFactor = 0.78f,
            orbitDistance = 0.36f,
            eccentricity = 0.03f,
            initialAngleRad = 1.9f,
        ),
        SolarPlanetDef(
            id = EARTH_ID,
            nameAr = "الأرض",
            subtitleAr = "عالمك اليومي والقارات",
            primaryColorHex = "#1D70B8",
            accentColorHex = "#34D399",
            atmosphereHex = "#7BE3FF",
            baseRadiusFactor = 0.88f,
            orbitDistance = 0.50f,
            eccentricity = 0.03f,
            initialAngleRad = 3.3f,
            isEarth = true,
            moons = listOf(
                SolarMoonDef("moon", "القمر", "تأملات ليلية وخواطر هادئة", "#E2E8F0", 1.78f, 0.27f, 2.2f, 0.6f),
            ),
        ),
        SolarPlanetDef(
            id = "mars",
            nameAr = "المريخ",
            subtitleAr = "الطموح والمشاريع والتحديات",
            primaryColorHex = "#D95D39",
            accentColorHex = "#9A3412",
            atmosphereHex = "#FDBA74",
            baseRadiusFactor = 0.70f,
            orbitDistance = 0.63f,
            eccentricity = 0.09f,
            initialAngleRad = 4.8f,
            moons = listOf(
                SolarMoonDef("phobos", "فوبوس", "مهام عاجلة وسريعة", "#D6D3D1", 1.55f, 0.20f, 3.0f, 0.2f),
                SolarMoonDef("deimos", "ديموس", "خطط بعيدة المدى", "#A8A29E", 2.05f, 0.18f, 1.7f, 2.8f),
            ),
        ),
        SolarPlanetDef(
            id = "jupiter",
            nameAr = "المشتري",
            subtitleAr = "الموسوعات والكتب والمعرفة الكبرى",
            primaryColorHex = "#D99B66",
            accentColorHex = "#9A5B32",
            atmosphereHex = "#FDE68A",
            baseRadiusFactor = 1.32f,
            orbitDistance = 0.80f,
            eccentricity = 0.05f,
            initialAngleRad = 0.95f,
            moons = listOf(
                SolarMoonDef("io", "آيو", "شرارة إبداع وبدايات", "#FCD34D", 1.52f, 0.19f, 2.8f, 0.5f),
                SolarMoonDef("europa", "قمر أوروبا", "أفكار صافية تحت الجليد", "#BAE6FD", 1.88f, 0.21f, 2.0f, 2.4f),
                SolarMoonDef("ganymede", "غانيميد", "أكبر قمر للأبحاث العميقة", "#CBD5E1", 2.25f, 0.24f, 1.4f, 4.4f),
            ),
        ),
        SolarPlanetDef(
            id = "saturn",
            nameAr = "زحل",
            subtitleAr = "حلقات الانضباط والتنظيم الزمني",
            primaryColorHex = "#E5C88B",
            accentColorHex = "#B59050",
            atmosphereHex = "#FEF08A",
            baseRadiusFactor = 1.15f,
            orbitDistance = 0.98f,
            eccentricity = 0.06f,
            hasRings = true,
            ringColorHex = "#EAD6A8",
            initialAngleRad = 2.65f,
            moons = listOf(
                SolarMoonDef("enceladus", "إنسيلادوس", "ومضات نقية ومنظمة", "#E0F2FE", 1.98f, 0.18f, 2.4f, 1.1f),
                SolarMoonDef("titan", "تيتان", "عوالم غنية بالقصص", "#FBBF24", 2.38f, 0.25f, 1.5f, 3.9f),
            ),
        ),
        SolarPlanetDef(
            id = "uranus",
            nameAr = "أورانوس",
            subtitleAr = "الابتكار والتفكير خارج الصندوق",
            primaryColorHex = "#67E8F9",
            accentColorHex = "#06B6D4",
            atmosphereHex = "#A5F3FC",
            baseRadiusFactor = 0.92f,
            orbitDistance = 1.14f,
            eccentricity = 0.05f,
            hasRings = true,
            ringColorHex = "#99F6E4",
            initialAngleRad = 4.15f,
            moons = listOf(
                SolarMoonDef("titania", "تيتانيا", "ملاحظات خيالية وفلسفية", "#CFFAFE", 1.80f, 0.20f, 2.0f, 1.7f),
            ),
        ),
        SolarPlanetDef(
            id = "neptune",
            nameAr = "نبتون",
            subtitleAr = "أعماق الأحلام والأسرار الهادئة",
            primaryColorHex = "#3B82F6",
            accentColorHex = "#1D4ED8",
            atmosphereHex = "#93C5FD",
            baseRadiusFactor = 0.90f,
            orbitDistance = 1.28f,
            eccentricity = 0.02f,
            initialAngleRad = 5.55f,
            moons = listOf(
                SolarMoonDef("triton", "ترايتون", "مدار معاكس للأفكار النادرة", "#BFDBFE", 1.85f, 0.22f, -1.9f, 2.1f),
            ),
        ),
    )

    fun mergeWithCustom(customRecords: List<CustomPlanetRecord>): List<SolarPlanetDef> {
        val overrideMap = customRecords.filter { it.isOverrideForDefault }.associateBy { it.id }
        val base = PLANETS.map { p ->
            val ov = overrideMap[p.id]
            if (ov != null) {
                p.copy(
                    nameAr = ov.nameAr.ifBlank { p.nameAr },
                    subtitleAr = ov.subtitleAr.ifBlank { p.subtitleAr },
                    radiusScale = ov.radiusScale.coerceIn(0.5f, 2.2f),
                    hasRings = ov.hasRings,
                    moons = if (ov.moons.isNotEmpty()) ov.moons else p.moons,
                )
            } else {
                p
            }
        }
        val extra = customRecords.filter { !it.isOverrideForDefault }.mapIndexed { idx, rec ->
            SolarPlanetDef(
                id = rec.id,
                nameAr = rec.nameAr.ifBlank { "كوكب مخصّص" },
                subtitleAr = rec.subtitleAr,
                primaryColorHex = rec.primaryColorHex,
                accentColorHex = rec.accentColorHex,
                atmosphereHex = rec.atmosphereHex,
                baseRadiusFactor = 0.85f,
                orbitDistance = rec.orbitDistance.coerceIn(0.28f, 1.55f),
                eccentricity = rec.eccentricity.coerceIn(0f, 0.22f),
                hasRings = rec.hasRings,
                initialAngleRad = (idx * 1.37f) % 6.28f,
                radiusScale = rec.radiusScale.coerceIn(0.5f, 2.2f),
                isCustom = true,
                moons = rec.moons,
            )
        }
        return base + extra
    }
}

@Serializable
data class WorldContinent(
    val id: String,
    val nameAr: String,
    val centerLatDeg: Float,
    val centerLonDeg: Float,
    val zoomScale: Float = 1.15f,
)

@Serializable
data class WorldCountry(
    val code: String,
    val nameAr: String,
    val continentId: String,
    val latDeg: Float,
    val lonDeg: Float,
    val flagEmoji: String,
    val priority: Int = 2,
)

object WorldCountryDirectory {
    val CONTINENTS: List<WorldContinent> = listOf(
        WorldContinent("asia", "آسيا", 30f, 82f, 1.12f),
        WorldContinent("africa", "أفريقيا", 6f, 20f, 1.15f),
        WorldContinent("europe", "أوروبا", 50f, 14f, 1.32f),
        WorldContinent("north_america", "أمريكا الشمالية", 39f, -98f, 1.14f),
        WorldContinent("south_america", "أمريكا الجنوبية", -15f, -60f, 1.18f),
        WorldContinent("oceania", "أوقيانوسيا", -25f, 136f, 1.25f),
    )

    /**
     * 88 curated world & Arab countries for offline 3D Earth mapping.
     * Priority 1 = always preferred in LOD label placement; Priority 2 = standard; Priority 3 = zoomed-in detail.
     */
    val COUNTRIES: List<WorldCountry> = listOf(
        // Arab World & Levant / Maghreb / Gulf (Priority 1)
        WorldCountry("PS", "فلسطين", "asia", 31.95f, 35.23f, "🇵🇸", 1),
        WorldCountry("TN", "تونس", "africa", 33.89f, 9.54f, "🇹🇳", 1),
        WorldCountry("EG", "مصر", "africa", 26.82f, 30.80f, "🇪🇬", 1),
        WorldCountry("SA", "السعودية", "asia", 23.89f, 45.08f, "🇸🇦", 1),
        WorldCountry("MA", "المغرب", "africa", 31.79f, -7.09f, "🇲🇦", 1),
        WorldCountry("DZ", "الجزائر", "africa", 28.03f, 1.66f, "🇩🇿", 1),
        WorldCountry("LY", "ليبيا", "africa", 26.34f, 17.23f, "🇱🇾", 2),
        WorldCountry("SD", "السودان", "africa", 15.50f, 32.56f, "🇸🇩", 2),
        WorldCountry("MR", "موريتانيا", "africa", 21.01f, -10.94f, "🇲🇷", 2),
        WorldCountry("SO", "الصومال", "africa", 5.15f, 46.20f, "🇸🇴", 2),
        WorldCountry("DJ", "جيبوتي", "africa", 11.83f, 42.59f, "🇩🇯", 3),
        WorldCountry("KM", "جزر القمر", "africa", -11.65f, 43.33f, "🇰🇲", 3),
        WorldCountry("JO", "الأردن", "asia", 31.24f, 36.51f, "🇯🇴", 2),
        WorldCountry("LB", "لبنان", "asia", 33.85f, 35.86f, "🇱🇧", 2),
        WorldCountry("SY", "سوريا", "asia", 34.80f, 38.99f, "🇸🇾", 2),
        WorldCountry("IQ", "العراق", "asia", 33.22f, 43.68f, "🇮🇶", 1),
        WorldCountry("AE", "الإمارات", "asia", 23.42f, 53.85f, "🇦🇪", 1),
        WorldCountry("QA", "قطر", "asia", 25.35f, 51.18f, "🇶🇦", 2),
        WorldCountry("KW", "الكويت", "asia", 29.31f, 47.48f, "🇰🇼", 2),
        WorldCountry("BH", "البحرين", "asia", 26.07f, 50.56f, "🇧🇭", 3),
        WorldCountry("OM", "عُمان", "asia", 21.47f, 55.98f, "🇴🇲", 2),
        WorldCountry("YE", "اليمن", "asia", 15.55f, 48.52f, "🇾🇪", 2),

        // Asia
        WorldCountry("TR", "تركيا", "asia", 38.96f, 35.24f, "🇹🇷", 1),
        WorldCountry("JP", "اليابان", "asia", 36.20f, 138.25f, "🇯🇵", 1),
        WorldCountry("CN", "الصين", "asia", 35.86f, 104.20f, "🇨🇳", 1),
        WorldCountry("IN", "الهند", "asia", 20.59f, 78.96f, "🇮🇳", 1),
        WorldCountry("KR", "كوريا الجنوبية", "asia", 35.91f, 127.77f, "🇰🇷", 1),
        WorldCountry("ID", "إندونيسيا", "asia", -0.79f, 113.92f, "🇮🇩", 1),
        WorldCountry("MY", "ماليزيا", "asia", 4.21f, 101.98f, "🇲🇾", 2),
        WorldCountry("PK", "باكستان", "asia", 30.38f, 69.35f, "🇵🇰", 2),
        WorldCountry("IR", "إيران", "asia", 32.43f, 53.69f, "🇮🇷", 2),
        WorldCountry("TH", "تايلاند", "asia", 15.87f, 100.99f, "🇹🇭", 2),
        WorldCountry("VN", "فيتنام", "asia", 14.06f, 108.28f, "🇻🇳", 2),
        WorldCountry("PH", "الفلبين", "asia", 12.88f, 121.77f, "🇵🇭", 2),
        WorldCountry("SG", "سنغافورة", "asia", 1.35f, 103.82f, "🇸🇬", 3),
        WorldCountry("KZ", "كازاخستان", "asia", 48.02f, 66.92f, "🇰🇿", 2),
        WorldCountry("UZ", "أوزبكستان", "asia", 41.38f, 64.59f, "🇺🇿", 3),
        WorldCountry("BD", "بنغلاديش", "asia", 23.68f, 90.36f, "🇧🇩", 3),
        WorldCountry("AF", "أفغانستان", "asia", 33.94f, 67.71f, "🇦🇫", 3),
        WorldCountry("MN", "منغوليا", "asia", 46.86f, 103.85f, "🇲🇳", 3),
        WorldCountry("LK", "سريلانكا", "asia", 7.87f, 80.77f, "🇱🇰", 3),
        WorldCountry("NP", "نيبال", "asia", 28.39f, 84.12f, "🇳🇵", 3),

        // Europe
        WorldCountry("FR", "فرنسا", "europe", 46.23f, 2.21f, "🇫🇷", 1),
        WorldCountry("DE", "ألمانيا", "europe", 51.17f, 10.45f, "🇩🇪", 1),
        WorldCountry("GB", "بريطانيا", "europe", 55.38f, -3.44f, "🇬🇧", 1),
        WorldCountry("IT", "إيطاليا", "europe", 41.87f, 12.57f, "🇮🇹", 1),
        WorldCountry("ES", "إسبانيا", "europe", 40.46f, -3.75f, "🇪🇸", 1),
        WorldCountry("RU", "روسيا", "europe", 61.52f, 105.32f, "🇷🇺", 1),
        WorldCountry("PT", "البرتغال", "europe", 39.40f, -8.22f, "🇵🇹", 2),
        WorldCountry("NL", "هولندا", "europe", 52.13f, 5.29f, "🇳🇱", 2),
        WorldCountry("BE", "بلجيكا", "europe", 50.50f, 4.47f, "🇧🇪", 3),
        WorldCountry("CH", "سويسرا", "europe", 46.82f, 8.23f, "🇨🇭", 2),
        WorldCountry("AT", "النمسا", "europe", 47.52f, 14.55f, "🇦🇹", 3),
        WorldCountry("SE", "السويد", "europe", 60.13f, 18.64f, "🇸🇪", 2),
        WorldCountry("NO", "النرويج", "europe", 60.47f, 8.47f, "🇳🇴", 2),
        WorldCountry("FI", "فنلندا", "europe", 61.92f, 25.75f, "🇫🇮", 2),
        WorldCountry("DK", "الدنمارك", "europe", 56.26f, 9.50f, "🇩🇰", 3),
        WorldCountry("PL", "بولندا", "europe", 51.92f, 19.15f, "🇵🇱", 2),
        WorldCountry("GR", "اليونان", "europe", 39.07f, 21.82f, "🇬🇷", 2),
        WorldCountry("IE", "أيرلندا", "europe", 53.14f, -7.69f, "🇮🇪", 2),
        WorldCountry("UA", "أوكرانيا", "europe", 48.38f, 31.17f, "🇺🇦", 2),
        WorldCountry("RO", "رومانيا", "europe", 45.94f, 24.97f, "🇷🇴", 3),
        WorldCountry("CZ", "التشيك", "europe", 49.82f, 15.47f, "🇨🇿", 3),
        WorldCountry("IS", "آيسلندا", "europe", 64.96f, -19.02f, "🇮🇸", 2),

        // Africa (Sub-Saharan)
        WorldCountry("ZA", "جنوب أفريقيا", "africa", -30.56f, 22.94f, "🇿🇦", 1),
        WorldCountry("NG", "نيجيريا", "africa", 9.08f, 8.68f, "🇳🇬", 1),
        WorldCountry("KE", "كينيا", "africa", -0.02f, 37.91f, "🇰🇪", 2),
        WorldCountry("ET", "إثيوبيا", "africa", 9.15f, 40.49f, "🇪🇹", 2),
        WorldCountry("GH", "غانا", "africa", 7.95f, -1.02f, "🇬🇭", 3),
        WorldCountry("SN", "السنغال", "africa", 14.50f, -14.45f, "🇸🇳", 2),
        WorldCountry("TZ", "تنزانيا", "africa", -6.37f, 34.89f, "🇹🇿", 2),
        WorldCountry("MG", "مدغشقر", "africa", -18.77f, 46.87f, "🇲🇬", 2),
        WorldCountry("CD", "الكونغو", "africa", -4.04f, 21.76f, "🇨🇩", 2),

        // North America
        WorldCountry("US", "أمريكا", "north_america", 37.09f, -95.71f, "🇺🇸", 1),
        WorldCountry("CA", "كندا", "north_america", 56.13f, -106.35f, "🇨🇦", 1),
        WorldCountry("MX", "المكسيك", "north_america", 23.63f, -102.55f, "🇲🇽", 1),
        WorldCountry("CU", "كوبا", "north_america", 21.52f, -77.78f, "🇨🇺", 2),
        WorldCountry("CR", "كوستاريكا", "north_america", 9.75f, -83.75f, "🇨🇷", 3),
        WorldCountry("PA", "بنما", "north_america", 8.54f, -80.78f, "🇵🇦", 3),

        // South America
        WorldCountry("BR", "البرازيل", "south_america", -14.24f, -51.93f, "🇧🇷", 1),
        WorldCountry("AR", "الأرجنتين", "south_america", -38.42f, -63.62f, "🇦🇷", 1),
        WorldCountry("CO", "كولومبيا", "south_america", 4.57f, -74.30f, "🇨🇴", 2),
        WorldCountry("CL", "تشيلي", "south_america", -35.68f, -71.54f, "🇨🇱", 2),
        WorldCountry("PE", "بيرو", "south_america", -9.19f, -75.02f, "🇵🇪", 2),
        WorldCountry("VE", "فنزويلا", "south_america", 6.42f, -66.59f, "🇻🇪", 3),

        // Oceania
        WorldCountry("AU", "أستراليا", "oceania", -25.27f, 133.78f, "🇦🇺", 1),
        WorldCountry("NZ", "نيوزيلندا", "oceania", -40.90f, 174.89f, "🇳🇿", 1),
        WorldCountry("FJ", "فيجي", "oceania", -17.71f, 178.07f, "🇫🇯", 3),
    )

    fun byCode(code: String?): WorldCountry? =
        if (code.isNullOrBlank()) null else COUNTRIES.firstOrNull { it.code.equals(code, ignoreCase = true) }

    fun continentById(id: String?): WorldContinent? =
        if (id.isNullOrBlank()) null else CONTINENTS.firstOrNull { it.id.equals(id, ignoreCase = true) }
}

/**
 * Lightweight 100% offline vector coastline polygons (latDeg, lonDeg) for 3D Earth rendering.
 * Zero network tiles, instant 60fps spherical projection.
 */
object WorldContinentPolygons {
    val POLYGONS: List<List<Pair<Float, Float>>> = listOf(
        // Africa
        listOf(
            35.8f to -5.5f, 36.8f to 3.0f, 37.2f to 10.2f, 32.8f to 13.0f, 32.0f to 20.0f,
            31.2f to 32.3f, 22.0f to 36.8f, 12.5f to 43.3f, 11.8f to 51.2f, 2.0f to 45.3f,
            -4.0f to 39.6f, -15.0f to 40.5f, -26.0f to 32.6f, -34.8f to 20.0f, -28.0f to 16.5f,
            -17.0f to 11.8f, -5.0f to 12.0f, 4.0f to 9.5f, 5.2f to -4.0f, 14.7f to -17.4f,
            21.0f to -17.0f, 28.0f to -13.0f, 35.8f to -5.5f,
        ),
        // Madagascar
        listOf(-12.2f to 49.3f, -15.5f to 50.4f, -25.0f to 47.0f, -24.8f to 44.0f, -16.0f to 45.0f, -12.2f to 49.3f),
        // Europe + Eurasia + Asia Mainland
        listOf(
            36.0f to -5.5f, 38.7f to -9.2f, 43.3f to -8.5f, 43.5f to -1.5f, 48.4f to -4.5f,
            51.0f to 2.5f, 54.0f to 8.5f, 57.5f to 10.5f, 59.0f to 5.5f, 64.0f to 10.0f,
            70.5f to 25.0f, 69.0f to 35.0f, 68.0f to 55.0f, 72.5f to 80.0f, 75.0f to 105.0f,
            71.0f to 135.0f, 66.5f to 170.0f, 58.0f to 162.0f, 52.0f to 141.0f, 42.5f to 131.0f,
            35.0f to 129.0f, 39.0f to 122.0f, 31.2f to 121.5f, 22.3f to 114.2f, 20.5f to 106.5f,
            10.5f to 107.0f, 13.5f to 100.5f, 1.5f to 103.8f, 8.0f to 98.3f, 16.5f to 96.2f,
            22.0f to 89.0f, 16.0f to 81.0f, 8.2f to 77.5f, 19.0f to 72.8f, 25.0f to 67.0f,
            25.5f to 57.0f, 29.8f to 48.5f, 24.5f to 54.5f, 22.5f to 59.8f, 12.8f to 45.0f,
            15.5f to 42.5f, 28.0f to 34.8f, 31.3f to 34.2f, 36.2f to 36.1f, 36.8f to 27.5f,
            40.8f to 26.2f, 37.9f to 23.7f, 40.5f to 19.4f, 45.5f to 13.6f, 40.0f to 18.2f,
            38.0f to 15.6f, 44.3f to 9.0f, 43.3f to 5.4f, 41.3f to 2.2f, 36.0f to -5.5f,
        ),
        // Great Britain & Ireland
        listOf(50.2f to -5.4f, 51.5f to 1.4f, 55.8f to -2.0f, 58.6f to -3.1f, 57.0f to -5.8f, 53.3f to -4.5f, 50.2f to -5.4f),
        // Japan
        listOf(31.5f to 130.6f, 34.5f to 136.9f, 38.2f to 141.0f, 43.5f to 145.0f, 41.8f to 140.2f, 35.6f to 135.2f, 31.5f to 130.6f),
        // Indonesia (Sumatra + Java + Borneo stylized)
        listOf(5.5f to 95.3f, -5.8f to 105.7f, -8.3f to 114.4f, -6.9f to 107.6f, 2.0f to 98.5f, 5.5f to 95.3f),
        listOf(6.8f to 117.0f, 1.0f to 118.5f, -3.5f to 115.5f, -2.5f to 110.0f, 2.0f to 109.5f, 6.8f to 117.0f),
        // North America
        listOf(
            70.0f to -162.0f, 70.2f to -130.0f, 68.5f to -95.0f, 62.5f to -78.0f, 53.0f to -56.0f,
            45.0f to -64.0f, 41.0f to -71.0f, 35.2f to -75.5f, 25.8f to -80.2f, 29.8f to -84.0f,
            29.3f to -94.8f, 21.0f to -97.3f, 21.3f to -87.0f, 15.5f to -84.0f, 8.8f to -79.5f,
            10.0f to -85.5f, 16.0f to -96.5f, 23.0f to -106.5f, 32.5f to -117.1f, 40.5f to -124.3f,
            48.5f to -124.7f, 58.0f to -136.5f, 60.5f to -151.0f, 56.0f to -162.0f, 65.5f to -168.0f,
            70.0f to -162.0f,
        ),
        // Greenland
        listOf(60.0f to -44.0f, 69.0f to -24.0f, 81.5f to -18.0f, 82.0f to -48.0f, 74.0f to -58.0f, 64.0f to -52.0f, 60.0f to -44.0f),
        // South America
        listOf(
            10.5f to -75.5f, 11.5f to -69.5f, 8.5f to -60.0f, 1.0f to -50.0f, -5.8f to -35.2f,
            -13.0f to -38.5f, -22.9f to -43.2f, -34.9f to -56.2f, -42.5f to -64.0f, -54.8f to -68.0f,
            -51.0f to -74.5f, -37.0f to -73.5f, -18.5f to -70.4f, -5.0f to -81.2f, 2.0f to -79.5f,
            8.5f to -77.5f, 10.5f to -75.5f,
        ),
        // Australia
        listOf(
            -12.4f to 130.8f, -11.5f to 142.5f, -20.0f to 148.8f, -28.0f to 153.5f, -37.5f to 149.9f,
            -38.2f to 141.0f, -34.5f to 135.5f, -32.0f to 126.0f, -34.8f to 115.2f, -22.0f to 114.0f,
            -15.5f to 123.5f, -12.4f to 130.8f,
        ),
        // New Zealand
        listOf(-35.2f to 174.0f, -39.5f to 177.5f, -46.4f to 168.0f, -43.5f to 170.0f, -38.5f to 174.5f, -35.2f to 174.0f),
    )
}
