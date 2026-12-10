package com.mileway.core.data.di

import com.mileway.core.data.database.MilewayDatabase
import com.mileway.core.data.database.buildMilewayDatabase
import com.mileway.core.data.location.SavedLocationsSource
import com.mileway.core.data.location.SavedLocationsStore
import com.mileway.core.data.model.display.InMemorySnapshotPublisher
import com.mileway.core.data.model.display.SnapshotPublisher
import com.mileway.core.data.model.network.LogMilesSubmitRequestV2
import com.mileway.core.data.otp.LocalOtpEngine
import com.mileway.core.data.outbox.LocationBatch
import com.mileway.core.data.outbox.LocationBatchOutbox
import com.mileway.core.data.outbox.TripDraft
import com.mileway.core.data.plugin.EmptyPersonaPresetProvider
import com.mileway.core.data.plugin.PersonaPresetProvider
import com.mileway.core.data.plugin.PluginDebugForceSource
import com.mileway.core.data.plugin.PluginDebugForceStore
import com.mileway.core.data.plugin.PluginRegistry
import com.mileway.core.data.review.SimulatedReviewEngine
import com.mileway.core.data.session.ActiveAccountSource
import com.mileway.core.data.session.ActiveAccountStore
import com.mileway.core.data.session.CredentialSource
import com.mileway.core.data.session.CredentialStore
import com.mileway.core.data.session.CurrentTrackDataSource
import com.mileway.core.data.session.CurrentTrackDataStore
import com.mileway.core.data.session.DelegationSessionController
import com.mileway.core.data.session.DelegationSessionSource
import com.mileway.core.data.session.MockAccountSessionCoordinator
import com.mileway.core.data.session.MockPostLoginInitializer
import com.mileway.core.data.session.PinHashSource
import com.mileway.core.data.session.PinHashStore
import com.mileway.core.data.session.PinLockoutSource
import com.mileway.core.data.session.PinLockoutStore
import com.mileway.core.data.session.SessionRepository
import com.mileway.core.data.session.SessionSource
import com.mileway.core.data.settings.AbnormalDetectionSettingsSource
import com.mileway.core.data.settings.AgentSessionStore
import com.mileway.core.data.settings.AgentSessionStoreImpl
import com.mileway.core.data.settings.DemoSettingsRepository
import com.mileway.core.data.settings.RegistryAbnormalDetectionSource
import com.mileway.core.data.settings.StorageRepository
import com.mileway.core.data.watch.PhoneSnapshotSync
import com.mileway.core.data.watch.SnapshotCache
import com.mileway.core.data.watch.SnapshotCacheStore
import com.siddharth.kmp.offlineoutbox.OpOutbox
import com.siddharth.kmp.offlineoutbox.OpOutboxDao
import com.siddharth.kmp.offlineoutbox.OutboxDatabase
import com.siddharth.kmp.offlineoutbox.RoomOpOutbox
import com.siddharth.kmp.offlineoutbox.RoomSubmitOutbox
import com.siddharth.kmp.offlineoutbox.SubmitDraftDao
import com.siddharth.kmp.offlineoutbox.SubmitOutbox
import com.siddharth.kmp.offlineoutbox.buildOutboxDatabase
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.Json
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val coreDataModule =
    module {
        single<MilewayDatabase> { buildMilewayDatabase(androidContext()) }
        single { get<MilewayDatabase>().locationDao() }
        single { get<MilewayDatabase>().savedTrackDao() }
        single { get<MilewayDatabase>().hardwareEventDao() }
        single { get<MilewayDatabase>().logMilesDraftDao() }
        single { get<MilewayDatabase>().logMilesFrequentRouteDao() }
        single { get<MilewayDatabase>().tripAttachmentDao() }
        single { get<MilewayDatabase>().mediaLibraryDao() }
        // Own separate Room DB (a library can't splice into MilewayDatabase's own @Database) — see
        // com.siddharth.kmp.offlineoutbox.OutboxDatabase.
        single<OutboxDatabase> { buildOutboxDatabase(androidContext()) }
        single<SubmitDraftDao> { get<OutboxDatabase>().submitDraftDao() }
        single<OpOutboxDao> { get<OutboxDatabase>().opOutboxDao() }
        // PLAN_V36 P7 (spec §8): the FIFO operation-log outbox — first consumer is
        // WhatsNewEngagementRecorder (feature:whatsnew); generic to any future local-first
        // analytics/event capture. No replay trigger wired yet — the backend phase owns that.
        single<OpOutbox> { RoomOpOutbox(get()) }
        single { get<MilewayDatabase>().agentDao() }
        single { get<MilewayDatabase>().draftExpenseDao() }
        single { get<MilewayDatabase>().voucherDao() }
        single { get<MilewayDatabase>().mockAccountDao() }
        single { get<MilewayDatabase>().vehicleDetailsDao() }
        single { get<MilewayDatabase>().vehicleDao() }
        single { get<MilewayDatabase>().vehicleAuditDao() }
        single { get<MilewayDatabase>().signatureDao() }
        single { get<MilewayDatabase>().favouriteRouteDao() }
        single { get<MilewayDatabase>().tourProgressDao() }
        single { get<MilewayDatabase>().passportDetailsDao() }
        single { get<MilewayDatabase>().delegationDao() }
        single { get<MilewayDatabase>().sessionDao() }
        single { get<MilewayDatabase>().notificationDao() }
        single { get<MilewayDatabase>().connectedAccountDao() }
        single { get<MilewayDatabase>().paymentWalletDao() }
        single { get<MilewayDatabase>().pluginOverrideDao() }
        single { get<MilewayDatabase>().savedPlaceDao() }
        single { get<MilewayDatabase>().destinationModeDao() }
        single { get<MilewayDatabase>().bannerDismissalDao() }
        // PLAN_V24 P13.1: the per-account persisted banner-dismissal store (priority banner stack).
        single {
            com.mileway.core.data.banner
                .BannerDismissalRepository(get(), get())
        }
        single { get<MilewayDatabase>().popupAckDao() }
        // PLAN_V24 P13.3: the per-account persisted forced-popup acknowledgement store (coordinator).
        single {
            com.mileway.core.data.popup
                .PopupAckRepository(get(), get())
        }
        single { get<MilewayDatabase>().clarificationDao() }
        single { get<MilewayDatabase>().approvalCommentDao() }
        single { get<MilewayDatabase>().bugReportDao() }
        // P31.MISC.1: shake-to-report capture store (local only, no backend).
        single {
            com.mileway.core.data.support
                .BugReportRepository(get())
        }
        single { get<MilewayDatabase>().emergencyContactDao() }
        // PLAN_V24 P3.5: shared by the profile management screen and the tracking SOS sheet.
        single {
            com.mileway.core.data.emergency
                .EmergencyContactsRepository(get())
        }
        single { get<MilewayDatabase>().documentDao() }
        single { get<MilewayDatabase>().referralTxnDao() }
        single { get<MilewayDatabase>().couponDao() }
        single { get<MilewayDatabase>().rewardCardDao() }
        single { get<MilewayDatabase>().campaignDao() }
        // PLAN_V24 P5.4: shared by the profile marketing hub and the HomeScreen marketing strip.
        single {
            com.mileway.core.data.campaign
                .CampaignRepository(get())
        }
        single { get<MilewayDatabase>().subscriptionDao() }
        // PLAN_V24 P6.2: subscription plans + single active-subscription lifecycle (mock purchase).
        single {
            com.mileway.core.data.subscription
                .SubscriptionRepository(get())
        }
        single { get<MilewayDatabase>().deletionRequestDao() }
        // PLAN_V24 P7.1: account-deletion lifecycle (REQUESTED→PROCESSING via SimulatedReviewEngine).
        single {
            com.mileway.core.data.lifecycle
                .DeletionRequestRepository(get(), get())
        }
        // PLAN_V24 P0.1: the Plugin Registry — single feature-composition mechanism. The PRESET
        // layer binds to EmptyPersonaPresetProvider until P0.2 supplies the real personas.
        single { PluginDebugForceStore(androidContext()) }
        single<PluginDebugForceSource> { get<PluginDebugForceStore>() }
        single<PersonaPresetProvider> { EmptyPersonaPresetProvider }
        // PLAN_V24 P0.4: the one OTP simulator, injected wherever a purpose needs a code.
        single { LocalOtpEngine() }
        // PLAN_V24 P0.5: async review simulator (KYC, referral payout, deletion, self-audit).
        single { SimulatedReviewEngine() }
        single {
            PluginRegistry(
                overrideDao = get(),
                activeAccount = get(),
                presets = get(),
                debugForce = get(),
            )
        }
        // PLAN_V24 P11.1: per-km policy-rate source (persona-gated by the registry).
        single {
            com.mileway.core.data.vehicle
                .VehicleRateRepository(get())
        }
        // PLAN_V24 P11.2: the multi-vehicle garage store (shared by profile UI + tracking default).
        single {
            com.mileway.core.data.vehicle
                .GarageRepository(get())
        }
        // PLAN_V24 P12.6: per-vehicle self-audit history (verdict via the shared SimulatedReviewEngine).
        single {
            com.mileway.core.data.vehicle
                .SelfAuditRepository(get(), get())
        }
        // PLAN_V24 P12.8: favourite routes pinned from completed trips (reads the shared SavedTrackDao).
        single {
            com.mileway.core.data.favourite
                .FavouriteRoutesRepository(get(), get())
        }
        // PLAN_V24 P11.3: the per-account head-home destination store (tracking panel + trip tag).
        single {
            com.mileway.core.data.location
                .DestinationModeRepository(get())
        }
        // PLAN_V24 P11.4: the Ecometer aggregation source (real completed-trip distances × factors).
        single {
            com.mileway.core.data.vehicle
                .EcometerRepository(get())
        }
        // PLAN_V24 P12.5: the per-account training-tour progress store (drives the tour + the completion badge).
        single {
            com.mileway.core.data.engagement
                .TourRepository(get(), get())
        }
        // PLAN_V24 P12.1: the badge board — earned milestones + seeded compliments + the P12.5 tour-complete badge.
        single {
            com.mileway.core.data.engagement
                .BadgeRepository(get(), get())
        }
        // PLAN_V24 P10.5: reverse-geocode source toggle, exposed as a named StateFlow so core:platform's
        // OfflineLocationNameResolver can read it by qualifier without depending on core:data.
        single<kotlinx.coroutines.flow.StateFlow<Boolean>>(
            org.koin.core.qualifier
                .named("reverseGeocodeRemote"),
        ) {
            get<PluginRegistry>()
                .observe("reverse_geocode_remote")
                .stateIn(
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default),
                    kotlinx.coroutines.flow.SharingStarted.Eagerly,
                    false,
                )
        }
        // P7.1: local, no-network post-login profile bootstrap (see MockPostLoginInitializer doc).
        single { MockPostLoginInitializer(get()) }
        single { SessionRepository(androidContext(), get()) }
        single<SessionSource> { get<SessionRepository>() }
        single { CurrentTrackDataStore(androidContext(), get()) }
        single<CurrentTrackDataSource> { get<CurrentTrackDataStore>() }
        single { ActiveAccountStore(androidContext()) }
        single<ActiveAccountSource> { get<ActiveAccountStore>() }
        // PLAN_V24 P7.3: session-delegation overlay ("Acting as <name>"), persisted like the session.
        single { DelegationSessionController(androidContext()) }
        single<DelegationSessionSource> { get<DelegationSessionController>() }
        single { PinHashStore(androidContext()) }
        single<PinHashSource> { get<PinHashStore>() }
        single { PinLockoutStore(androidContext()) }
        single<PinLockoutSource> { get<PinLockoutStore>() }
        // PLAN_V24 P1.4: a shared clock singleton (PinViewModel injects it for tiered-lockout timing).
        single<kotlin.time.Clock> { kotlin.time.Clock.System }
        // PLAN_V24 P1.5: mock login credential store (change-password + forgot-password).
        single<CredentialSource> { CredentialStore(androidContext()) }
        single { DemoSettingsRepository(androidContext()) }
        // Location switching: recents/favorites/saved places (offline, DataStore-backed).
        single<SavedLocationsSource> { SavedLocationsStore(androidContext()) }
        // PLAN_V24 P10.3: abnormal-detection thresholds are registry-backed VALUE plugins now, so
        // the override source just projects the registry (one store, two surfaces).
        single<AbnormalDetectionSettingsSource> { RegistryAbnormalDetectionSource(get()) }
        // P6.6: Preferences' Storage tile — real on-device cache-size readout + clear-cache action.
        single { StorageRepository(androidContext()) }
        // P3.4: pause/restore hook run before ProfileViewModel.CommitAccountSwitch flips the
        // active-account pointer.
        single { MockAccountSessionCoordinator(get(), get(), get()) }
        single<AgentSessionStore> { AgentSessionStoreImpl(androidContext()) }
        single { Json { ignoreUnknownKeys = true } }
        single<SubmitOutbox<TripDraft>> { RoomSubmitOutbox(get(), get(), TripDraft.serializer()) }
        // Wave 3: Log Miles submit goes through the durable outbox too (LogMilesSubmitUseCase).
        single<SubmitOutbox<LogMilesSubmitRequestV2>> { RoomSubmitOutbox(get(), get(), LogMilesSubmitRequestV2.serializer()) }
        // Wave 4 §2.3: location batches drained by LocationDataSyncer go through the same outbox.
        single<LocationBatchOutbox> { RoomSubmitOutbox(get(), get(), LocationBatch.serializer()) }
        // L.1: in-process snapshot channel for glanceable surfaces (publish + observe).
        single { InMemorySnapshotPublisher() }
        single<SnapshotPublisher> { get<InMemorySnapshotPublisher>() }
        // P6.1: cross-process snapshot cache for the widget/extension process.
        single { SnapshotCacheStore(androidContext()) }
        single<SnapshotCache> { get<SnapshotCacheStore>() }
        // P2.9: observe+push loop over WatchSyncBridge — flavor-agnostic (see its doc comment); the
        // WatchSyncBridge binding itself is flavor-specific (gms/noGms PlatformServicesKoinEntry).
        single { PhoneSnapshotSync(get(), get()) }
        // L2: the claim-domain persistence lane — see Migrations.MIGRATION_48_49.
        single { get<MilewayDatabase>().reportDao() }
        single { get<MilewayDatabase>().claimLineDao() }
        single { get<MilewayDatabase>().approvalStepDao() }
        single { get<MilewayDatabase>().policyViolationDao() }
        single { get<MilewayDatabase>().perDiemRateDao() }
        single { get<MilewayDatabase>().delegateAssignmentDao() }
        single { get<MilewayDatabase>().periodLockDao() }
        single { get<MilewayDatabase>().glMappingDao() }
        single { get<MilewayDatabase>().statementImportDao() }
        single { get<MilewayDatabase>().pendingPaymentJournalDao() }
        single {
            com.mileway.core.data.claim
                .ReportRepository(get(), get(), get(), get(), get(), database = get())
        }
        single {
            com.mileway.core.data.claim
                .ReportPayoutProcessor(get(), get(), get())
        }
        single<com.mileway.core.data.claim.BackfillMarker> {
            com.mileway.core.data.claim
                .DataStoreBackfillMarker(androidContext())
        }
        single {
            com.mileway.core.data.claim
                .LegacyMileageBackfillWorker(get(), get(), get(), get())
        }
    }
