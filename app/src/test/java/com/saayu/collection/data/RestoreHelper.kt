package com.saayu.collection.data

import android.content.Context
import java.io.File
import java.io.InputStream
import java.util.UUID

/** The whole restore as the person goes through it: check, safety backup, confirm, then what happens at the next start. */
suspend fun restoreNow(context: Context, db: AppDatabase, open: () -> InputStream?) {
    val manager = RestoreManager(context, db)
    val preview = manager.inspect(fromLaptop = false, open = open)
    check(preview is RestoreState.Preview) { preview.toString() }
    manager.confirmMissing(true)
    val safety = File(context.cacheDir, "safety-${UUID.randomUUID()}.zip")
    val ready = manager.safety(FileTarget(safety))
    check(ready is RestoreState.SafetyReady) { ready.toString() }
    val committed = manager.commit(restoreSettings = true)
    check(committed is RestoreState.Restarting) { committed.toString() }
    db.close()
    check(RestoreStartup.run(context) == RestoreStartup.Outcome.RESTORED)
    RestoreStartup.finish(context)
}
