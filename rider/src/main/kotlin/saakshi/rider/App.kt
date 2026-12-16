package saakshi.rider

import android.app.Application
import android.content.Context

class App : Application() {
    lateinit var graph: Graph

    override fun onCreate() {
        super.onCreate()
        graph = Graph(this)
    }
}

val Context.graph: Graph get() = (applicationContext as App).graph
