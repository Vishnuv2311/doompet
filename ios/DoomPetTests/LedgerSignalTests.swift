import Testing
@testable import DoomPet

/// The Monitor records hits while DoomPet may be open (a changed limit fires the passed marks again within seconds),
/// so it signals, and Home reloads.
struct LedgerSignalTests {
    @Test(.timeLimit(.minutes(1))) func aPostReachesTheListener() async {
        var changes = LedgerSignal.changes().makeAsyncIterator()
        LedgerSignal.post()
        #expect(await changes.next() != nil)
    }
}
