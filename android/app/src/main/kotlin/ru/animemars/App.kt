package ru.animemars

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import ru.animemars.core.Aggregator
import ru.animemars.data.AppDatabase
import ru.animemars.data.AuthRepository
import ru.animemars.data.LibraryRepository
import ru.animemars.data.Prefs
import ru.animemars.data.SourceRegistry

class App : Application() {
    val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val prefs by lazy { Prefs(this) }
    private val db by lazy { AppDatabase.create(this) }
    val auth by lazy { AuthRepository(db.users(), prefs) }
    val library by lazy { LibraryRepository(db.library(), prefs) }
    val registry by lazy { SourceRegistry(prefs) }
    val aggregator by lazy { Aggregator { registry.sources() } }
}

val Context.app: App get() = applicationContext as App
