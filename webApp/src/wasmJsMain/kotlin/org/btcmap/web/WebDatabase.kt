package org.btcmap.web

import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.web.WebWorkerSQLiteDriver
import org.w3c.dom.Worker

/** Creates the module worker the database driver talks to. */
@JsFun("(url) => new Worker(url, { type: 'module' })")
private external fun createModuleWorker(url: String): Worker

/**
 * The browser's SQLite: a Web Worker running `sqlite-wasm` over the OPFS
 * storage pool, which is what persists the database across reloads.
 */
fun webSqliteDriver(): SQLiteDriver =
    WebWorkerSQLiteDriver(createModuleWorker("sqlite-worker.mjs"))
