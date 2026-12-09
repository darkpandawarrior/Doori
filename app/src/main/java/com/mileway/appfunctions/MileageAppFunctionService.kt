package com.mileway.appfunctions

import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import com.mileway.core.data.watch.SnapshotCache
import com.mileway.feature.logging.repository.ExpenseRepository
import com.mileway.feature.tracking.watch.WatchFacade
import org.koin.mp.KoinPlatform

/**
 * The agent-facing entry point. The AppFunctions compiler generates `MileageAppFunctionService` (the concrete
 * service declared in the manifest) and the `mileage_app_functions.xml` description from this class.
 *
 * AppFunctions 1.1 dropped `AppFunctionContext`, `AppFunctionConfiguration` and the enclosing-class factory, so
 * the Koin lookup that used to live in `MilewayApplication` is here, resolved on first call. The functions only
 * delegate to [MileageAppFunctions], which holds the logic and is what the unit tests build directly.
 */
@AppFunctionServiceEntryPoint(
    serviceName = "MileageAppFunctionService",
    appFunctionXmlFileName = "mileage_app_functions",
)
abstract class BaseMileageAppFunctionService : AppFunctionService() {
    private val functions: MileageAppFunctions by lazy {
        val koin = KoinPlatform.getKoin()
        MileageAppFunctions(
            watchFacade = koin.get<WatchFacade>(),
            expenseRepository = koin.get<ExpenseRepository>(),
            snapshotCache = koin.get<SnapshotCache>(),
        )
    }

    /**
     * Starts tracking a new mileage trip.
     * Required workflow: call [getTodaySummary] first if the user wants to know whether a trip is
     * already active, calling this while one is active leaves the existing trip running unchanged.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun startTrackingTrip() = functions.startTrackingTrip()

    /**
     * Stops the currently active mileage trip, if any.
     * This is a no-op (does not throw) when no trip is currently active.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun stopTrackingTrip() = functions.stopTrackingTrip()

    /**
     * Records a new expense with the given category, amount and optional merchant/note.
     * Amounts above 5,000 rupees are automatically flagged as needing manager approval; the returned
     * [LoggedExpense.requiresApproval] reflects this, no further confirmation is needed from the
     * user for the recording step itself.
     *
     * @param category One of: Food, Travel, Accommodation, Office Supplies, Communication,
     * Medical, Other. An unrecognized value is treated as "Other".
     * @param amountRupees The expense amount in rupees. Must be greater than zero.
     * @param merchantName The merchant or vendor name. If blank, a generic placeholder is used.
     * @param note An optional free-text note about the expense.
     * @return The [LoggedExpense] that was recorded, including its generated id and approval status.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun logExpense(
        category: String,
        amountRupees: Double,
        // AppFunctions 1.1 only allows an optional parameter to be nullable, so the "" defaults live here.
        merchantName: String? = null,
        note: String? = null,
    ): LoggedExpense = functions.logExpense(category, amountRupees, merchantName.orEmpty(), note.orEmpty())

    /**
     * Returns today's tracking and expense activity: distance tracked today, whether a trip is
     * currently active, and today's logged expense total/count.
     *
     * @return The current [TodaySummary].
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getTodaySummary(): TodaySummary = functions.getTodaySummary()
}
