package com.hearthlist.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

class HouseholdDb(context: Context) : SQLiteOpenHelper(context, "hearthlist.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE rooms(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL UNIQUE,notes TEXT NOT NULL DEFAULT '')")
        db.execSQL("""CREATE TABLE items(
            id INTEGER PRIMARY KEY AUTOINCREMENT, room_id INTEGER, name TEXT NOT NULL,
            category TEXT NOT NULL DEFAULT '', quantity INTEGER NOT NULL DEFAULT 1,
            condition TEXT NOT NULL DEFAULT 'Good', purchase_date TEXT NOT NULL DEFAULT '',
            price TEXT NOT NULL DEFAULT '', notes TEXT NOT NULL DEFAULT '',
            serial_number TEXT NOT NULL DEFAULT '', warranty_provider TEXT NOT NULL DEFAULT '',
            warranty_expiry TEXT NOT NULL DEFAULT '')""")
        db.execSQL("CREATE TABLE maintenance(id INTEGER PRIMARY KEY AUTOINCREMENT,title TEXT NOT NULL,due_date TEXT NOT NULL,repeat TEXT NOT NULL DEFAULT 'Once',notes TEXT NOT NULL DEFAULT '',done INTEGER NOT NULL DEFAULT 0)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE items ADD COLUMN serial_number TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE items ADD COLUMN warranty_provider TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE items ADD COLUMN warranty_expiry TEXT NOT NULL DEFAULT ''")
        }
    }

    fun add(table: String, values: ContentValues): Long {
        require(table in setOf("rooms", "items", "maintenance"))
        return writableDatabase.insertOrThrow(table, null, values)
    }

    fun rows(table: String): List<Map<String, String>> {
        require(table in setOf("rooms", "items", "maintenance"))
        val result = mutableListOf<Map<String, String>>()
        readableDatabase.rawQuery("SELECT * FROM $table ORDER BY id DESC", null).use { cursor ->
            while (cursor.moveToNext()) {
                val row = mutableMapOf<String, String>()
                for (i in 0 until cursor.columnCount) {
                    row[cursor.getColumnName(i)] = if (cursor.isNull(i)) "" else cursor.getString(i)
                }
                result.add(row)
            }
        }
        return result
    }

    fun update(table: String, id: Long, values: ContentValues): Int {
        require(table in setOf("rooms", "items", "maintenance"))
        return writableDatabase.update(table, values, "id=?", arrayOf(id.toString()))
    }

    fun delete(table: String, id: Long) {
        require(table in setOf("rooms", "items", "maintenance"))
        if (table == "rooms") {
            writableDatabase.execSQL("UPDATE items SET room_id=NULL WHERE room_id=?", arrayOf(id))
        }
        writableDatabase.delete(table, "id=?", arrayOf(id.toString()))
    }

    fun markDone(id: Long, done: Boolean) {
        writableDatabase.execSQL("UPDATE maintenance SET done=? WHERE id=?", arrayOf(if (done) 1 else 0, id))
    }

    fun exportBackup(): String {
        val root = JSONObject().put("format", BackupContract.FORMAT).put("version", BackupContract.VERSION)
        listOf("rooms", "items", "maintenance").forEach { table ->
            val array = JSONArray()
            rows(table).forEach { row ->
                val item = JSONObject()
                row.forEach { (key, value) -> item.put(key, value) }
                array.put(item)
            }
            root.put(table, array)
        }
        return root.toString(2)
    }

    fun importBackup(raw: String) {
        val root = JSONObject(raw)
        require(root.optString("format") == BackupContract.FORMAT && root.optInt("version") == BackupContract.VERSION)
        val rooms = root.getJSONArray("rooms")
        val items = root.getJSONArray("items")
        val tasks = root.getJSONArray("maintenance")
        require(rooms.length() <= 5000 && items.length() <= 20000 && tasks.length() <= 10000)
        val roomIdList = (0 until rooms.length()).map { rooms.getJSONObject(it).getLong("id") }
        require(roomIdList.all { it > 0L } && roomIdList.distinct().size == roomIdList.size)
        val roomIds = roomIdList.toSet()
        val roomNames = (0 until rooms.length()).map { rooms.getJSONObject(it).optString("name").trim() }
        require(roomNames.all { it.isNotBlank() } && roomNames.distinct().size == roomNames.size)
        val itemIdList = (0 until items.length()).map { items.getJSONObject(it).getLong("id") }
        val taskIdList = (0 until tasks.length()).map { tasks.getJSONObject(it).getLong("id") }
        require(itemIdList.all { it > 0L } && itemIdList.distinct().size == itemIdList.size)
        require(taskIdList.all { it > 0L } && taskIdList.distinct().size == taskIdList.size)
        for (i in 0 until items.length()) {
            val item = items.getJSONObject(i)
            require(item.optString("name").isNotBlank())
            require(item.optInt("quantity", 1) in 1..100000)
            require(!item.has("room_id") || item.isNull("room_id") || item.optString("room_id").isBlank() || item.optLong("room_id", -1L) in roomIds)
            val purchaseDate = item.optString("purchase_date")
            val warrantyExpiry = item.optString("warranty_expiry")
            require(purchaseDate.isBlank() || DateInput.isValid(purchaseDate))
            require(warrantyExpiry.isBlank() || DateInput.isValid(warrantyExpiry))
        }
        for (i in 0 until tasks.length()) {
            val task = tasks.getJSONObject(i)
            require(task.optString("title").isNotBlank())
            require(DateInput.isValid(task.optString("due_date")))
            require(task.optString("repeat") in setOf("Once", "Daily", "Weekly"))
            require(task.optInt("done", 0) in 0..1)
        }

        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("items", null, null)
            db.delete("maintenance", null, null)
            db.delete("rooms", null, null)
            fun copy(table: String, array: JSONArray, keys: List<String>) {
                for (i in 0 until array.length()) {
                    val source = array.getJSONObject(i)
                    val values = ContentValues()
                    keys.forEach { key ->
                        if (source.has(key) && !source.isNull(key)) {
                            when (key) {
                                "id", "room_id", "quantity", "done" -> values.put(key, source.optLong(key))
                                else -> values.put(key, source.optString(key))
                            }
                        }
                    }
                    db.insertOrThrow(table, null, values)
                }
            }
            copy("rooms", rooms, listOf("id", "name", "notes"))
            copy("items", items, listOf("id", "room_id", "name", "category", "quantity", "condition", "purchase_date", "price", "notes", "serial_number", "warranty_provider", "warranty_expiry"))
            copy("maintenance", tasks, listOf("id", "title", "due_date", "repeat", "notes", "done"))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
