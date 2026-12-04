package app.landlordrepair

import android.app.Application
import app.landlordrepair.data.initLandlordPlatform

class LandlordApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initLandlordPlatform(this)
    }
}
