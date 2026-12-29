package com.carloshardev.fotoorden

import android.app.Application
import com.carloshardev.fotoorden.data.FotoOrdenRepository

class FotoOrdenApp : Application() {
  val repository: FotoOrdenRepository by lazy {
    FotoOrdenRepository(this)
  }
}
