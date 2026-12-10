package org.btcmap.db.table.event

const val TABLE = "event"

const val ID = "id"
const val LAT = "lat"
const val LON = "lon"
const val NAME = "name"
const val WEBSITE = "website"
const val DESCRIPTION = "description"
const val STARTS_AT = "starts_at"
const val ENDS_AT = "ends_at"
const val PLACE_OSM_ID = "place_osm_id"
const val UPDATED_AT = "updated_at"
const val DELETED_AT = "deleted_at"

const val CREATE = """
    CREATE TABLE $TABLE (
        $ID INTEGER PRIMARY KEY NOT NULL,
        $LAT REAL NOT NULL,
        $LON REAL NOT NULL,
        $NAME TEXT NOT NULL,
        $WEBSITE TEXT,
        $DESCRIPTION TEXT,
        $STARTS_AT TEXT NOT NULL,
        $ENDS_AT TEXT,
        $PLACE_OSM_ID TEXT,
        $UPDATED_AT TEXT NOT NULL,
        $DELETED_AT TEXT
    );
 """

// See place.CREATE_INDEX_UPDATED_AT: same cursor read, same expression index.
const val CREATE_INDEX_UPDATED_AT =
    "CREATE INDEX event_updated_at ON $TABLE(julianday($UPDATED_AT));"

// Serves selectByBounds.
const val CREATE_INDEX_BOUNDS = "CREATE INDEX event_bounds ON $TABLE($LAT, $LON);"