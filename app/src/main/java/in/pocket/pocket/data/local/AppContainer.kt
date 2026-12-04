package `in`.marxen.pocket.data.local

import android.content.Context
import `in`.marxen.pocket.data.prefs.PocketPrefs
import `in`.marxen.pocket.data.repository.InvestmentRepository
import `in`.marxen.pocket.data.repository.TransactionRepository
import `in`.marxen.pocket.update.UpdateRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database = PocketDatabase.getInstance(appContext)
    val repository = TransactionRepository(
        database.transactionDao(),
        database.categoryDao(),
        database.subcategoryDao(),
    )
    val investmentRepository = InvestmentRepository(database.investmentDao())
    val prefs = PocketPrefs(appContext)
    val updateRepository = UpdateRepository(appContext, prefs)
}
