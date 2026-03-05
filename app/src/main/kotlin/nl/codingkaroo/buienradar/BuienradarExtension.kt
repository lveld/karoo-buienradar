package nl.codingkaroo.buienradar

import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.extension.KarooExtension

class BuienradarExtension : KarooExtension("buienradar", "1") {

    private val karooSystem: KarooSystemService by lazy { KarooSystemService(this) }

    override val types by lazy {
        listOf(
            RainForecastDataType(karooSystem, extension),
            RadarMapDataType(karooSystem, extension),
        )
    }

    override fun onCreate() {
        super.onCreate()
        karooSystem.connect { }
    }

    override fun onDestroy() {
        karooSystem.disconnect()
        super.onDestroy()
    }
}
