package com.example.data.ganj

import android.content.Context
import kotlinx.coroutines.flow.Flow

class GanjRepository(private val dao: GanjDao) {

    constructor(context: Context) : this(GanjDatabase.getInstance(context).ganjDao())

    val allPoetsWithBooks: Flow<List<PoetWithBooks>> = dao.observeAllPoetsWithBooks()

    suspend fun ensureSeeded() {
        if (dao.getPoetCount() == 0) {
            dao.replaceCatalog(
                poets = GanjSeedData.buildSeedPoets(),
                books = GanjSeedData.buildSeedBooks()
            )
        }
    }
}
