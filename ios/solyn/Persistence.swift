//
//  Persistence.swift
//  solyn
//
//  Core Data persistence controller with CloudKit sync support.
//  All data is stored locally and optionally synced via user's personal iCloud.
//
//  Created by Karthikeyan NG on 01/12/25.
//

import CoreData
import CloudKit
import DailyVoxTwinEngine

/// Manages Core Data persistence with optional CloudKit synchronization.
/// Data is stored locally on device and synced through user's personal iCloud account.
struct PersistenceController {
    
    // MARK: - Shared Instance
    
    static let shared = PersistenceController()

    /// App Group identifier for sharing data with widgets
    static let appGroupIdentifier = "group.com.dailyvox.app"

    @MainActor
    static let preview: PersistenceController = {
        let result = PersistenceController(inMemory: true)
        let viewContext = result.container.viewContext
        for i in 0..<10 {
            let entry = DiaryEntry(context: viewContext)
            let now = Calendar.current.date(byAdding: .day, value: -i, to: Date())!
            entry.id = UUID()
            entry.date = now
            entry.createdAt = now
            entry.updatedAt = now
            entry.text = "Sample entry for preview day \(i + 1)"  // i18n-ignore: preview-only sample data
            entry.isStarred = i % 3 == 0
        }
        do {
            try viewContext.save()
        } catch {
            let nsError = error as NSError
            fatalError("Unresolved error \(nsError), \(nsError.userInfo)")
        }
        return result
    }()

    let container: NSPersistentCloudKitContainer

    // MARK: - Initialization
    
    init(inMemory: Bool = false) {
        container = NSPersistentCloudKitContainer(name: "solyn")

        // Configure store location
        // Data is stored in the shared App Group container so widgets can access it
        let storeURL: URL
        if inMemory {
            storeURL = URL(fileURLWithPath: "/dev/null")
        } else if let appGroupURL = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: PersistenceController.appGroupIdentifier) {
            storeURL = appGroupURL.appendingPathComponent("solyn.sqlite")
        } else {
            // Fallback to default directory if App Group is unavailable
            storeURL = NSPersistentCloudKitContainer.defaultDirectoryURL().appendingPathComponent("solyn.sqlite")
        }

        let description = NSPersistentStoreDescription(url: storeURL)

        // Only enable CloudKit if iCloud is available and properly configured
        if PersistenceController.shouldEnableCloudKit {
            description.cloudKitContainerOptions = NSPersistentCloudKitContainerOptions(
                containerIdentifier: PersistenceController.cloudKitContainerIdentifier
            )
        }

        // File protection (iOS only - not available on macOS)
        #if os(iOS)
        // Use completeUntilFirstUserAuthentication (not .complete) so the widget
        // can read the shared App Group store while the device is locked.
        // .complete makes the file unreadable whenever locked → widget shows zero.
        description.setOption(FileProtectionType.completeUntilFirstUserAuthentication as NSObject,
                              forKey: NSPersistentStoreFileProtectionKey)
        #endif

        // Enable history tracking (works with or without CloudKit)
        description.setOption(true as NSNumber, forKey: NSPersistentHistoryTrackingKey)
        description.setOption(true as NSNumber, forKey: NSPersistentStoreRemoteChangeNotificationPostOptionKey)

        container.persistentStoreDescriptions = [description]

        container.loadPersistentStores { (storeDescription, error) in
            if let error = error as NSError? {
                // Log error but don't crash - app can work without CloudKit
                // Note: In production, consider using os_log instead of print
                #if DEBUG
                print("Core Data error: \(error), \(error.userInfo)")
                #endif
            }
        }

        // One-time CloudKit schema deployment (DEBUG only).
        // Run once on a development build while signed into iCloud, then promote
        // the schema to the Production environment in the CloudKit Dashboard.
        // Without this, a shipped/TestFlight build hits an empty Production schema
        // and sync silently never happens — the most common "iCloud never syncs" cause.
        #if DEBUG
        if !inMemory && PersistenceController.shouldEnableCloudKit {
            do {
                try container.initializeCloudKitSchema(options: [])
            } catch {
                print("CloudKit schema init failed (expected if already deployed): \(error)")
            }
        }
        #endif

        // Configure view context
        container.viewContext.automaticallyMergesChangesFromParent = true
        container.viewContext.mergePolicy = NSMergeByPropertyObjectTrumpMergePolicy

        // Listen for remote changes (only relevant when CloudKit is enabled)
        let coordinator = container.persistentStoreCoordinator
        let viewContext = container.viewContext
        NotificationCenter.default.addObserver(
            forName: .NSPersistentStoreRemoteChange,
            object: coordinator,
            queue: .main
        ) { _ in
            // Refresh the view context when remote changes arrive
            viewContext.refreshAllObjects()
        }

        // 1.16 Privacy check: the last time a sync with iCloud actually
        // finished, so the page can state it instead of implying it.
        NotificationCenter.default.addObserver(
            forName: NSPersistentCloudKitContainer.eventChangedNotification,
            object: container,
            queue: .main
        ) { note in
            guard let event = note.userInfo?[NSPersistentCloudKitContainer.eventNotificationUserInfoKey]
                    as? NSPersistentCloudKitContainer.Event,
                  event.type != .setup, event.succeeded, let end = event.endDate
            else { return }
            UserDefaults.standard.set(end, forKey: PersistenceController.lastCloudSyncKey)
        }
    }

    /// When a CloudKit import or export last finished successfully.
    static let lastCloudSyncKey = "lastCloudSyncAt"

    static var lastCloudSync: Date? {
        UserDefaults.standard.object(forKey: lastCloudSyncKey) as? Date
    }

    /// Check if CloudKit should be enabled (requires both iCloud availability and user preference)
    private static var shouldEnableCloudKit: Bool {
        let defaults = UserDefaults.standard
        // v1.5.1 migration — sync is now OFF by default for NEW installs so the
        // "your entries live on this iPhone" promise matches the code. We decide
        // once, the first time the preference is read without having been set:
        // an install that has already completed onboarding is an existing user
        // who was silently syncing on the old default, so we preserve their sync
        // (nobody's data quietly stops); a fresh install starts off.
        if defaults.object(forKey: "iCloudSyncEnabled") == nil {
            let isExistingInstall = defaults.bool(forKey: "hasCompletedOnboarding")
            defaults.set(isExistingInstall, forKey: "iCloudSyncEnabled")
        }
        let userEnabled = defaults.bool(forKey: "iCloudSyncEnabled")
        return userEnabled && FileManager.default.ubiquityIdentityToken != nil
    }

    /// CloudKit container identifier based on bundle ID
    private static var cloudKitContainerIdentifier: String {
        let bundleId = Bundle.main.bundleIdentifier ?? "com.dailyvox.app"
        return "iCloud.\(bundleId)"  // i18n-ignore: CloudKit container identifier
    }

    // MARK: - Sync Control

    /// Check if iCloud is available
    static var isCloudAvailable: Bool {
        FileManager.default.ubiquityIdentityToken != nil
    }

    /// Whether entries are actually leaving this device right now.
    ///
    /// Public because the privacy ledger and the shareable receipt both have to
    /// state it. They used to print "0 BYTES UPLOADED" as a constant while this
    /// very class was syncing to CloudKit; a claim nothing can falsify is not a
    /// claim. Mirrors `shouldEnableCloudKit`, which stays private because it is
    /// also the one place allowed to write the migration default.
    static var isCloudSyncActive: Bool {
        UserDefaults.standard.bool(forKey: "iCloudSyncEnabled") && isCloudAvailable
    }

    /// Enable or disable CloudKit sync at runtime
    func setCloudSyncEnabled(_ enabled: Bool) {
        guard let store = container.persistentStoreCoordinator.persistentStores.first,
              let storeURL = store.url else { return }

        do {
            if enabled && PersistenceController.isCloudAvailable {
                // Re-enable CloudKit sync
                let options = NSPersistentCloudKitContainerOptions(
                    containerIdentifier: PersistenceController.cloudKitContainerIdentifier
                )
                let description = NSPersistentStoreDescription(url: storeURL)
                description.cloudKitContainerOptions = options
                try container.persistentStoreCoordinator.remove(store)
                #if os(iOS)
                description.setOption(FileProtectionType.completeUntilFirstUserAuthentication as NSObject,
                                      forKey: NSPersistentStoreFileProtectionKey)
                #endif
                description.setOption(true as NSNumber, forKey: NSPersistentHistoryTrackingKey)
                description.setOption(true as NSNumber, forKey: NSPersistentStoreRemoteChangeNotificationPostOptionKey)
                container.persistentStoreDescriptions = [description]
                container.loadPersistentStores { _, _ in }
            } else {
                // Disable CloudKit sync — remove and re-add store without CloudKit options
                try container.persistentStoreCoordinator.remove(store)
                let description = NSPersistentStoreDescription(url: storeURL)
                description.cloudKitContainerOptions = nil
                #if os(iOS)
                description.setOption(FileProtectionType.completeUntilFirstUserAuthentication as NSObject,
                                      forKey: NSPersistentStoreFileProtectionKey)
                #endif
                description.setOption(true as NSNumber, forKey: NSPersistentHistoryTrackingKey)
                description.setOption(true as NSNumber, forKey: NSPersistentStoreRemoteChangeNotificationPostOptionKey)
                container.persistentStoreDescriptions = [description]
                container.loadPersistentStores { _, _ in }
            }
            container.viewContext.automaticallyMergesChangesFromParent = true
            container.viewContext.mergePolicy = NSMergeByPropertyObjectTrumpMergePolicy
        } catch {
            #if DEBUG
            print("Failed to toggle CloudKit sync: \(error)")
            #endif
        }
    }
}

// MARK: - Twin Engine Persistence Bridge

/// Core Data + CloudKit-backed store the DailyVoxTwinEngine writes its state through.
/// Maps each key to an `AIState` row by `type`, exactly as the in-tree engine did
/// (keys "digital_twin" / "user_profile"), so existing synced state loads unchanged.
struct CoreDataTwinStateStore: TwinStateStore {
    func loadState(forKey key: String) -> Data? {
        let context = PersistenceController.shared.container.viewContext
        let request = NSFetchRequest<AIState>(entityName: "AIState")
        request.predicate = NSPredicate(format: "type == %@", key)
        return (try? context.fetch(request).first)?.payload
    }

    func saveState(_ data: Data, forKey key: String) {
        let context = PersistenceController.shared.container.newBackgroundContext()
        context.perform {
            let request = NSFetchRequest<AIState>(entityName: "AIState")
            request.predicate = NSPredicate(format: "type == %@", key)
            let existing = try? context.fetch(request).first
            let state = existing ?? AIState(context: context)
            if existing == nil {
                state.id = UUID()
                state.type = key
            }
            state.payload = data
            state.updatedAt = Date()
            try? context.save()
        }
    }
}

// MARK: - DiaryEntry → TwinEntryInput

extension DiaryEntry {
    /// Persistence-agnostic snapshot fed to the analysis engines (InsightsEngine,
    /// TwinPredictionEngine) in place of the Core Data object.
    var twinInput: TwinEntryInput {
        TwinEntryInput(
            date: date,
            text: text,
            // The user's mood only: a suggested one is the app's reading of
            // this same text, and the engines would count it as a report.
            mood: userMood,
            duration: duration,
            isStarred: isStarred
        )
    }
}
