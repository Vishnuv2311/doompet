package dev.vishnuv.realitycheck.util

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

// Reads from other apps' content providers (a shared pack, shared pictures). A binder call ignores interruption, so a
// provider that never answers keeps its thread after the read's timeout gives up. These reads share two threads, so
// such a provider can hold at most two, and the app's other IO goes on; a read waiting behind them times out as usual.
val ForeignReads: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(2, "foreign-reads")
