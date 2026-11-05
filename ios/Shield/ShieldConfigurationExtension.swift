import ManagedSettings
import ManagedSettingsUI
import UIKit

// Fills Apple's block screen for a locked app: Cat at today's stage, in Cat's words, Night stage colours.
// The class name must match NSExtensionPrincipalClass in Info.plist.
class ShieldConfigurationExtension: ShieldConfigurationDataSource {
    override func configuration(shielding application: Application) -> ShieldConfiguration {
        shield(named: application.localizedDisplayName)
    }

    override func configuration(shielding application: Application, in category: ActivityCategory) -> ShieldConfiguration {
        shield(named: application.localizedDisplayName)
    }

    override func configuration(shielding webDomain: WebDomain) -> ShieldConfiguration {
        shield(named: webDomain.domain)
    }

    override func configuration(shielding webDomain: WebDomain, in category: ActivityCategory) -> ShieldConfiguration {
        shield(named: webDomain.domain)
    }

    private func shield(named name: String?) -> ShieldConfiguration {
        let ledger = Ledger.shared
        let text = ShieldText.make(appName: name, limitMinutes: ledger.limitMinutes)
        return ShieldConfiguration(
            backgroundBlurStyle: nil,
            backgroundColor: Palette.bg,
            icon: UIImage(named: ledger.day(on: .now).art),
            title: ShieldConfiguration.Label(text: text.title, color: Palette.t1),
            subtitle: ShieldConfiguration.Label(text: text.subtitle, color: Palette.t2),
            primaryButtonLabel: ShieldConfiguration.Label(text: text.button, color: Palette.shieldButtonText),
            primaryButtonBackgroundColor: Palette.accent)
    }
}
