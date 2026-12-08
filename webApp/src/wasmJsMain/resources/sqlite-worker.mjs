/**
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import sqlite3InitModule from './sqlite3.mjs';

let sqlite3 = null;
// The class the worker opens databases with: the OPFS pool's database class
// when the browser offers one, otherwise sqlite3's in-memory database. The
// SAH-pool VFS needs no COOP/COEP headers, unlike the plain OPFS VFS.
let Db = null;
// Why the database could not be opened, if it could not. Requests are answered
// with this instead of being left pending.
let initError = null;

const BUSY_MESSAGE = 'Could not open the local database. BTC Map is probably ' +
    'already open in another tab; close the other tabs and reload this page.';

// Maps to track active database connections and prepared statements by their unique IDs.
const databases = new Map(); // stores databaseId -> SQLiteDbObject
const statements = new Map(); // stores statementId -> SQLiteStatementObject

// Counters to generate unique IDs for new database connections and statements.
let nextDatabaseId = 0;
let nextStatementId = 0;

function openRequest(id, requestData) {
    try {
        const newDatabaseId = nextDatabaseId++;
        const newDatabase = new Db(requestData.fileName);
        databases.set(newDatabaseId, newDatabase);
        postMessage({'id': id, data: {'databaseId': newDatabaseId}});
    } catch (error) {
        postMessage({'id': id, error: error.message});
    }
}

function prepareRequest(id, requestData) {
    try {
        const newStatementId = nextStatementId++;
        const resultData = {
            'statementId': newStatementId,
            'parameterCount': 0,
            'columnNames': []
        };
        const database = databases.get(requestData.databaseId);
        if (!database) {
            postMessage({'id': id, error: "Invalid database ID: " + requestData.databaseId});
            return;
        }
        const statement = database.prepare(requestData.sql);
        statements.set(newStatementId, statement);
        resultData.parameterCount = sqlite3.capi.sqlite3_bind_parameter_count(statement);
        for (let i = 0; i < statement.columnCount; i++) {
            resultData.columnNames.push(sqlite3.capi.sqlite3_column_name(statement, i));
        }
        postMessage({'id': id, data: resultData});
    } catch (error) {
        postMessage({'id': id, error: error.message});
    }
}

function stepRequest(id, requestData) {
    const statement = statements.get(requestData.statementId);
    if (!statement) {
        postMessage({'id': id, error: "Invalid statement ID: " + requestData.statementId});
        return;
    }
    try {
        const resultData = {
            'rows': [],
            'columnTypes': []
        };
        statement.reset();
        statement.clearBindings();
        for (let i = 0; i < requestData.bindings.length; i++) {
            statement.bind(i + 1, requestData.bindings[i]);
        }
        while (statement.step()) {
            if (!resultData.columnTypes.length) {
                for (let i = 0; i < statement.columnCount; i++) {
                    resultData.columnTypes.push(sqlite3.capi.sqlite3_column_type(statement, i));
                }
            }
            resultData.rows.push(statement.get([]));
        }
        postMessage({'id': id, data: resultData});
    } catch (error) {
        postMessage({'id': id, error: error.message});
    }
}

function closeRequest(id, requestData) {
    if (requestData.statementId !== undefined && requestData.statementId != null) {
        const statement = statements.get(requestData.statementId);
        if (!statement) {
            postMessage({'id': id, error: "Invalid statement ID: " + requestData.statementId});
            return;
        }
        try {
            statement.finalize();
            statements.delete(requestData.statementId);
        } catch (error) {
            postMessage({'id': id, error: error.message});
        }
    }

    if (requestData.databaseId !== undefined && requestData.databaseId != null) {
        const database = databases.get(requestData.databaseId);
        if (!database) {
            postMessage({'id': id, error: "Invalid database ID: " + requestData.databaseId});
            return;
        }
        try {
            database.close();
            databases.delete(requestData.databaseId);
        } catch (error) {
            postMessage({'id': id, error: error.message});
        }
    }
}

// A map that links command names (strings) to their respective handler functions.
const commandMap = {
    'open': openRequest,
    'prepare': prepareRequest,
    'step': stepRequest,
    'close': closeRequest,
};

function handleMessage(e) {
    const requestMsg = e.data;
    if (!Object.hasOwn(requestMsg, 'data') && requestMsg.data == null) {
        postMessage(
            {'id': requestMsg.id, 'error': "Invalid request, missing 'data'."}
        );
        return;
    }
    if (!Object.hasOwn(requestMsg.data, 'cmd') && requestMsg.data.cmd == null) {
        postMessage(
            {'id': requestMsg.id, 'error': "Invalid request, missing 'cmd'."}
        );
        return;
    }
    const command = requestMsg.data.cmd;
    const requestHandler = commandMap[command];
    if (requestHandler) {
        requestHandler(requestMsg.id, requestMsg.data);
    } else {
        postMessage(
            {'id': requestMsg.id, 'error': "Invalid request, unknown command: '" + command + "'."}
        );
    }
}

const messageQueue = [];
onmessage = (e) => {
    if (Db) {
        handleMessage(e);
    } else if (initError) {
        postMessage({'id': e.data?.id, 'error': initError});
    } else {
        messageQueue.push(e);
    }
};

/**
 * Answers every queued request with [initError], so the host's database open
 * fails with a message instead of waiting forever.
 */
function failQueuedRequests() {
    while (messageQueue.length > 0) {
        postMessage({'id': messageQueue.shift().data?.id, 'error': initError});
    }
}

/**
 * Whether this context can open an OPFS database. Private windows (Firefox
 * among them) reject the directory lookup even though the API exists, and
 * those get an in-memory database instead of a shared, locked one.
 */
async function hasOpfs() {
    try {
        if (!navigator.storage || !navigator.storage.getDirectory) return false;
        await navigator.storage.getDirectory();
        return true;
    } catch {
        return false;
    }
}

sqlite3InitModule().then(async instance => {
    sqlite3 = instance;
    if (await hasOpfs()) {
        try {
            const poolUtil = await sqlite3.installOpfsSAHPoolVfs({ name: 'btcmap-sahpool' });
            Db = poolUtil.OpfsSAHPoolDb;
        } catch (error) {
            // The pool is single-tab: a second tab cannot take it. Refuse to
            // start rather than silently writing to a throwaway in-memory
            // database while another tab holds the real one.
            console.warn('btcmap: could not open the OPFS database', error);
            initError = BUSY_MESSAGE;
            failQueuedRequests();
            return;
        }
    } else {
        // No OPFS at all: a private window, or a browser that does not offer
        // it. Every tab gets its own in-memory database, so there is nothing
        // to lock, and the app re-seeds from the CDN on the next start.
        console.info('btcmap: no OPFS, using an in-memory database');
        Db = sqlite3.oo1.DB;
    }
    while (messageQueue.length > 0) {
        handleMessage(messageQueue.shift());
    }
}).catch(error => {
    console.error('sqlite worker failed:', error);
    initError = 'Could not load the local database: ' + error;
    failQueuedRequests();
});
