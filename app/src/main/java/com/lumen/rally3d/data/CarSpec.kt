package com.lumen.rally3d.data

enum class CarId {
    GOOD_OLDIE,
    RED_DANGER,
    AZURE_RACER,
    FAST_RACER
}

data class CarSpec(
    val id: CarId,
    val displayName: String,
    val tierLabel: String,
    val unlockPoints: Int,
    val topSpeedMps: Float,      // internal meters/sec
    val displayTopKmh: Int,
    val acceleration: Float,     // m/s^2
    val turnRate: Float,         // rad/s at optimal speed
    val driftGrip: Float,        // higher = snaps back faster, lower = longer slides
    val offroadRetention: Float, // 0..1 speed retention off-road
    val bodyColor: Int,          // ARGB
    val stripeColor: Int,        // ARGB
    val accentColor: Int,        // ARGB
    val hasRearWing: Boolean,
    val hasHoodScoop: Boolean
) {
    val speedStat: Int get() = ((displayTopKmh - 130) * 100 / 75).coerceIn(35, 100)
    val accelStat: Int get() = ((acceleration - 14f) * 100f / 14f).toInt().coerceIn(35, 100)
    val handlingStat: Int get() = ((turnRate - 1.7f) * 100f / 1.1f).toInt().coerceIn(35, 100)
}

object CarCatalog {
    val cars: List<CarSpec> = listOf(
        CarSpec(
            id = CarId.GOOD_OLDIE,
            displayName = "Good Oldie",
            tierLabel = "STARTER",
            unlockPoints = 0,
            topSpeedMps = 43.0f,
            displayTopKmh = 155,
            acceleration = 18.5f,
            turnRate = 2.15f,
            driftGrip = 5.4f,
            offroadRetention = 0.72f,
            bodyColor = 0xFFD94A1E.toInt(),
            stripeColor = 0xFFF2F2F2.toInt(),
            accentColor = 0xFF22262D.toInt(),
            hasRearWing = false,
            hasHoodScoop = false
        ),
        CarSpec(
            id = CarId.RED_DANGER,
            displayName = "Red Danger",
            tierLabel = "BRONZE TIER",
            unlockPoints = 10,
            topSpeedMps = 46.8f,
            displayTopKmh = 168,
            acceleration = 20.8f,
            turnRate = 2.28f,
            driftGrip = 5.1f,
            offroadRetention = 0.76f,
            bodyColor = 0xFFCC1122.toInt(),
            stripeColor = 0xFF1A1A1F.toInt(),
            accentColor = 0xFFFFD000.toInt(),
            hasRearWing = true,
            hasHoodScoop = true
        ),
        CarSpec(
            id = CarId.AZURE_RACER,
            displayName = "Azure Racer",
            tierLabel = "SILVER TIER",
            unlockPoints = 24,
            topSpeedMps = 50.2f,
            displayTopKmh = 181,
            acceleration = 23.0f,
            turnRate = 2.45f,
            driftGrip = 5.6f,
            offroadRetention = 0.80f,
            bodyColor = 0xFF145CE0.toInt(),
            stripeColor = 0xFFFFCC11.toInt(),
            accentColor = 0xFFFFFFFF.toInt(),
            hasRearWing = true,
            hasHoodScoop = true
        ),
        CarSpec(
            id = CarId.FAST_RACER,
            displayName = "Fast Racer",
            tierLabel = "GOLD TIER",
            unlockPoints = 40,
            topSpeedMps = 54.5f,
            displayTopKmh = 196,
            acceleration = 25.8f,
            turnRate = 2.62f,
            driftGrip = 5.9f,
            offroadRetention = 0.84f,
            bodyColor = 0xFFD5DCE6.toInt(),
            stripeColor = 0xFFFF5500.toInt(),
            accentColor = 0xFF132238.toInt(),
            hasRearWing = true,
            hasHoodScoop = true
        )
    )

    fun byId(id: CarId): CarSpec = cars.first { it.id == id }
}
