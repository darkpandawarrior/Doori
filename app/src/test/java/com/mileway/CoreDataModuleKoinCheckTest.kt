package com.mileway

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.mileway.core.data.di.coreDataModule
import com.mileway.core.data.watch.WatchSyncBridge
import io.mockk.mockk
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.test.check.checkModules
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Resolves EVERY definition in the real [coreDataModule] (Room DBs, DAOs, repositories, outboxes).
 *
 * [KoinGraphTest] swaps the whole Room layer for fakes, so it cannot see a bad binding in this
 * module. That is how kmp-toolkit #90 (DAO return types became `StandaloneOpOutboxDao`) crashed
 * every launch with NoDefinitionFoundException while the suite stayed green; the fix was
 * `single<OpOutboxDao> { ... }` (#288). `checkModules` runs each definition lambda, so a binding
 * registered under the wrong type fails here instead of on a device.
 *
 * Robolectric supplies a real Context; Room builds lazily so no database file is opened.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class CoreDataModuleKoinCheckTest {
    @Test
    fun `every coreDataModule definition resolves`() {
        koinApplication {
            androidContext(ApplicationProvider.getApplicationContext<Application>())
            // WatchSyncBridge is bound by the app/wear module, outside coreDataModule.
            modules(coreDataModule, module { single<WatchSyncBridge> { mockk(relaxed = true) } })
            checkModules()
        }
    }
}
