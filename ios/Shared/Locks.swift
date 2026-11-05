import FamilyControls
import ManagedSettings

/// The shield on the picked apps, in a store of DoomPet's own, so lifting it touches nothing else
nonisolated enum Locks {
    private static var store: ManagedSettingsStore { ManagedSettingsStore(named: .limits) }

    static func lock(_ selection: FamilyActivitySelection) {
        let store = store
        let categories = selection.categoryTokens
        store.shield.applications = selection.applicationTokens.isEmpty ? nil : selection.applicationTokens
        store.shield.applicationCategories = categories.isEmpty ? nil : .specific(categories)
        store.shield.webDomains = selection.webDomainTokens.isEmpty ? nil : selection.webDomainTokens
        store.shield.webDomainCategories = categories.isEmpty ? nil : .specific(categories)
    }

    static func unlock() {
        store.clearAllSettings()
    }
}

extension ManagedSettingsStore.Name {
    nonisolated static let limits = Self("limits")
}

extension FamilyActivitySelection {
    /// Apps, categories and websites together
    nonisolated var pickedCount: Int {
        applicationTokens.count + categoryTokens.count + webDomainTokens.count
    }
}
