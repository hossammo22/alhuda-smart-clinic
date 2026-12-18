package com.alhuda.smartclinic

import android.app.Application
import com.alhuda.smartclinic.data.Store

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
    }
}
