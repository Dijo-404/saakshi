package saakshi.rider

import android.app.Application
import android.content.Context
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import saakshi.rider.shift.ShiftService
import saakshi.rider.shift.Tile

class App : Application() {
    lateinit var graph: Graph

    override fun onCreate() {
        super.onCreate()
        graph = Graph(this)
        // A shift started or ended in the app updates the Quick Settings tile (D52).
        MainScope().launch { ShiftService.running.drop(1).collect { Tile.refresh(this@App) } }
    }
}

val Context.graph: Graph get() = (applicationContext as App).graph
