package com.example

import android.app.Application
import com.example.data.repository.AppContainer

class HbaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
