import Foundation

/// Tells DoomPet that an extension changed the ledger. The Monitor records hits while DoomPet may be open (a changed
/// limit fires the passed marks again within seconds), and Home must show them. A Darwin notification carries no data.
nonisolated enum LedgerSignal {
    static let name = "dev.vishnuv.realitycheck.ledger"

    static func post() {
        CFNotificationCenterPostNotification(CFNotificationCenterGetDarwinNotifyCenter(),
                                             CFNotificationName(name as CFString), nil, nil, true)
    }

    /// One element per post from any process, until the stream ends
    static func changes() -> AsyncStream<Void> {
        let (stream, continuation) = AsyncStream<Void>.makeStream(bufferingPolicy: .bufferingNewest(1))
        let listener = Unmanaged.passRetained(Listener(continuation)).toOpaque()
        CFNotificationCenterAddObserver(CFNotificationCenterGetDarwinNotifyCenter(), listener, { _, listener, _, _, _ in
            guard let listener else { return }
            Unmanaged<Listener>.fromOpaque(listener).takeUnretainedValue().continuation.yield()
        }, name as CFString, nil, .deliverImmediately)
        continuation.onTermination = { [listener = UInt(bitPattern: listener)] _ in
            let pointer = UnsafeMutableRawPointer(bitPattern: listener)!
            CFNotificationCenterRemoveObserver(CFNotificationCenterGetDarwinNotifyCenter(), pointer,
                                               CFNotificationName(name as CFString), nil)
            Unmanaged<Listener>.fromOpaque(pointer).release()
        }
        return stream
    }

    private final class Listener: Sendable {
        let continuation: AsyncStream<Void>.Continuation

        init(_ continuation: AsyncStream<Void>.Continuation) {
            self.continuation = continuation
        }
    }
}
