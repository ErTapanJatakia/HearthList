package com.hearthlist.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private lateinit var db: HouseholdDb
    private var page = "home"
    private lateinit var body: LinearLayout

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun label(value: String, size: Float = 16f, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(0xff172b4d.toInt())
        if (bold) setTypeface(null, 1)
        setPadding(dp(5), dp(8), dp(5), dp(8))
    }
    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        setOnClickListener { action() }
    }
    private fun field(hintText: String) = EditText(this).apply { hint = hintText }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        db = HouseholdDb(this)
        render()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 301)
        }
    }

    override fun onResume() {
        super.onResume()
        if (::db.isInitialized) ReminderScheduler.sync(this, db.rows("maintenance"))
    }

    private fun render() {
        val root = LinearLayout(this).apply {
            orientation = 1
            setPadding(dp(16), dp(10), dp(16), dp(8))
            setBackgroundColor(0xfff4f6f8.toInt())
        }
        val header = LinearLayout(this).apply { orientation = 0; gravity = Gravity.CENTER_VERTICAL }
        header.addView(LinearLayout(this).apply {
            orientation = 1
            addView(label("HearthList", 25f, true))
            addView(label(getString(R.string.tagline), 12f))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(button("⋮") { backupMenu() })
        root.addView(header)

        val nav = LinearLayout(this).apply { orientation = 0 }
        listOf("home" to R.string.home, "rooms" to R.string.rooms, "items" to R.string.inventory, "maintenance" to R.string.maintenance).forEach { (key, resource) ->
            nav.addView(button(getString(resource)) { page = key; render() }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(nav)
        val scroll = ScrollView(this)
        body = LinearLayout(this).apply { orientation = 1 }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        when (page) {
            "home" -> {
                body.addView(label(getString(R.string.home_overview), 21f, true))
                body.addView(label(getString(R.string.dashboard_counts, db.rows("rooms").size, db.rows("items").size, db.rows("maintenance").size), 16f, true))
                body.addView(label(getString(R.string.upcoming_maintenance), 18f, true))
                val upcoming = db.rows("maintenance").filter { it["done"] != "1" }.take(5)
                if (upcoming.isEmpty()) body.addView(label(getString(R.string.no_upcoming_maintenance)))
                upcoming.forEach {
                    body.addView(label("• ${it["title"]} — ${it["due_date"]}"))
                }
                body.addView(button(getString(R.string.add_item)) { page = "items"; render() })
            }
            "rooms" -> {
                body.addView(label(getString(R.string.rooms), 21f, true))
                body.addView(button(getString(R.string.add_room)) { addRoom() })
                showRows("rooms")
            }
            "items" -> {
                body.addView(label(getString(R.string.inventory), 21f, true))
                body.addView(button(getString(R.string.add_item)) { addItem() })
                showRows("items")
            }
            else -> {
                body.addView(label(getString(R.string.maintenance_planner), 21f, true))
                body.addView(button(getString(R.string.add_task)) { addTask() })
                val tasks = db.rows("maintenance")
                if (tasks.isEmpty()) body.addView(label(getString(R.string.empty_maintenance)))
                tasks.forEach { row ->
                    val line = LinearLayout(this).apply { orientation = 0; gravity = Gravity.CENTER_VERTICAL }
                    line.addView(label((if (row["done"] == "1") "✓ " else "□ ") + row["title"] + "\n" + row["due_date"] + " · " + getString(when (row["repeat"]) { "Daily" -> R.string.repeat_daily; "Weekly" -> R.string.repeat_weekly; else -> R.string.repeat_once })), LinearLayout.LayoutParams(0, -2, 1f))
                    line.addView(button("✎") { editTask(row) })
                    line.addView(button(getString(if (row["done"] == "1") R.string.undo else R.string.done)) {
                        val id = row["id"]!!.toLong()
                        val completed = row["done"] != "1"
                        db.markDone(id, completed)
                        if (completed) ReminderScheduler.cancel(this, id)
                        else db.rows("maintenance").firstOrNull { it["id"]?.toLongOrNull() == id }?.let { ReminderScheduler.schedule(this, it) }
                        render()
                    })
                    line.addView(button("×") {
                        val id = row["id"]!!.toLong()
                        ReminderScheduler.cancel(this, id)
                        db.delete("maintenance", id)
                        render()
                    })
                    body.addView(line)
                }
            }
        }
        setContentView(root)
    }

    private fun showRows(table: String) {
        val rows = db.rows(table)
        if (rows.isEmpty()) body.addView(label(getString(R.string.empty)))
        rows.forEach { row ->
            val line = LinearLayout(this).apply { orientation = 0; gravity = Gravity.CENTER_VERTICAL }
            val details = if (table == "rooms") row["notes"].orEmpty() else {
                val roomName = db.rows("rooms").firstOrNull { it["id"] == row["room_id"] }?.get("name") ?: getString(R.string.unassigned)
                buildString {
                    append(getString(R.string.item_summary, row["quantity"], getString(when (row["condition"]) { "Fair" -> R.string.condition_fair; "Needs repair" -> R.string.condition_repair; else -> R.string.condition_good }), row["category"]))
                    append(" · ${roomName}")
                    if (!row["serial_number"].isNullOrBlank()) append("\n" + getString(R.string.serial_number_value, row["serial_number"]))
                    if (!row["warranty_provider"].isNullOrBlank() || !row["warranty_expiry"].isNullOrBlank()) {
                        append("\n" + getString(R.string.warranty_value, row["warranty_provider"], row["warranty_expiry"]))
                    }
                }
            }
            line.addView(LinearLayout(this).apply {
                orientation = 1
                addView(label(row["name"].orEmpty(), 16f, true))
                addView(label(details, 12f))
            }, LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(button("✎") { if (table == "rooms") editRoom(row) else editItem(row) })
            line.addView(button("×") { db.delete(table, row["id"]!!.toLong()); render() })
            body.addView(line)
        }
    }

    private fun showDialog(title: String, content: LinearLayout, save: () -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setView(content)
            .setPositiveButton(getString(R.string.save)) { _, _ -> save(); render() }
            .setNegativeButton(getString(R.string.cancel), null).show()
    }

    private fun addRoom() {
        val name = field(getString(R.string.room_name))
        val notes = field(getString(R.string.notes))
        val box = LinearLayout(this).apply { orientation = 1; setPadding(dp(18), 0, dp(18), 0); addView(name); addView(notes) }
        showDialog(getString(R.string.new_room), box) {
            val roomName = name.text.toString().trim()
            when {
                roomName.isBlank() -> Toast.makeText(this, getString(R.string.name_required), Toast.LENGTH_LONG).show()
                db.rows("rooms").any { it["name"].equals(roomName, ignoreCase = true) } ->
                    Toast.makeText(this, getString(R.string.duplicate_room), Toast.LENGTH_LONG).show()
                else -> db.add("rooms", ContentValues().apply {
                    put("name", roomName); put("notes", notes.text.toString().trim())
                })
            }
        }
    }

    private fun addItem() {
        val name = field(getString(R.string.item_name))
        val category = field(getString(R.string.category))
        val quantity = field(getString(R.string.quantity)).apply { setText("1"); inputType = 2 }
        val condition = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf(getString(R.string.condition_good), getString(R.string.condition_fair), getString(R.string.condition_repair)))
        }
        val rooms = db.rows("rooms")
        val roomOptions = listOf(getString(R.string.unassigned)) + rooms.map { it["name"].orEmpty() }
        val room = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, roomOptions)
        }
        val purchaseDate = field(getString(R.string.purchase_date_hint))
        val price = field(getString(R.string.purchase_price))
        val serial = field(getString(R.string.serial_hint))
        val warrantyProvider = field(getString(R.string.warranty_provider))
        val warrantyExpiry = field(getString(R.string.warranty_expiry_hint))
        val notes = field(getString(R.string.notes))
        val box = LinearLayout(this).apply {
            orientation = 1; setPadding(dp(18), 0, dp(18), 0)
            listOf<View>(name, category, quantity, condition, room, purchaseDate, price, serial, warrantyProvider, warrantyExpiry, notes).forEach { addView(it) }
        }
        showDialog(getString(R.string.new_inventory_item), box) {
            val purchase = purchaseDate.text.toString().trim()
            val expiry = warrantyExpiry.text.toString().trim()
            if (name.text.isNotBlank() && (purchase.isBlank() || validDate(purchase)) && (expiry.isBlank() || validDate(expiry))) {
                val selectedRoom = rooms.getOrNull(room.selectedItemPosition - 1)
                db.add("items", ContentValues().apply {
                    put("name", name.text.toString().trim())
                    put("category", category.text.toString().trim())
                    put("quantity", quantity.text.toString().toIntOrNull()?.coerceIn(1, 100000) ?: 1)
                    put("condition", listOf("Good", "Fair", "Needs repair")[condition.selectedItemPosition])
                    if (selectedRoom != null) put("room_id", selectedRoom["id"]!!.toLong())
                    put("purchase_date", purchaseDate.text.toString().trim())
                    put("price", price.text.toString().trim())
                    put("serial_number", serial.text.toString().trim())
                    put("warranty_provider", warrantyProvider.text.toString().trim())
                    put("warranty_expiry", expiry)
                    put("notes", notes.text.toString().trim())
                })
            } else if (purchase.isNotBlank() && !validDate(purchase)) {
                Toast.makeText(this, getString(R.string.invalid_purchase_date), Toast.LENGTH_LONG).show()
            } else if (expiry.isNotBlank() && !validDate(expiry)) {
                Toast.makeText(this, getString(R.string.invalid_warranty_date), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun addTask() {
        val title = field(getString(R.string.task_title))
        val dueDate = field(getString(R.string.due_date_hint))
        val repeat = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf(getString(R.string.repeat_once), getString(R.string.repeat_daily), getString(R.string.repeat_weekly)))
        }
        val notes = field(getString(R.string.notes))
        val box = LinearLayout(this).apply {
            orientation = 1; setPadding(dp(18), 0, dp(18), 0)
            addView(title); addView(dueDate); addView(repeat); addView(notes)
        }
        AlertDialog.Builder(this).setTitle(getString(R.string.new_maintenance_task)).setView(box)
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                if (title.text.isNotBlank() && validDate(dueDate.text.toString().trim())) {
                    db.add("maintenance", ContentValues().apply {
                        put("title", title.text.toString().trim()); put("due_date", dueDate.text.toString())
                        put("repeat", listOf("Once", "Daily", "Weekly")[repeat.selectedItemPosition]); put("notes", notes.text.toString())
                    })
                    ReminderScheduler.sync(this, db.rows("maintenance"))
                } else Toast.makeText(this, getString(R.string.invalid_due_date), Toast.LENGTH_LONG).show()
                render()
            }.setNegativeButton(getString(R.string.cancel), null).show()
    }

    private fun editRoom(row: Map<String, String>) {
        val name = field(getString(R.string.room_name)).apply { setText(row["name"].orEmpty()) }
        val notes = field(getString(R.string.notes)).apply { setText(row["notes"].orEmpty()) }
        val box = LinearLayout(this).apply { orientation = 1; setPadding(dp(18), 0, dp(18), 0); addView(name); addView(notes) }
        showDialog(getString(R.string.edit_room), box) {
            val roomName = name.text.toString().trim()
            when {
                roomName.isBlank() -> Toast.makeText(this, getString(R.string.name_required), Toast.LENGTH_LONG).show()
                db.rows("rooms").any { it["id"] != row["id"] && it["name"].equals(roomName, ignoreCase = true) } ->
                    Toast.makeText(this, getString(R.string.duplicate_room), Toast.LENGTH_LONG).show()
                else -> db.update("rooms", row["id"]!!.toLong(), ContentValues().apply {
                    put("name", roomName); put("notes", notes.text.toString().trim())
                })
            }
        }
    }

    private fun editItem(row: Map<String, String>) {
        val name = field(getString(R.string.item_name)).apply { setText(row["name"].orEmpty()) }
        val category = field(getString(R.string.category)).apply { setText(row["category"].orEmpty()) }
        val quantity = field(getString(R.string.quantity)).apply { setText(row["quantity"] ?: "1"); inputType = 2 }
        val conditionValues = listOf("Good", "Fair", "Needs repair")
        val condition = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf(getString(R.string.condition_good), getString(R.string.condition_fair), getString(R.string.condition_repair)))
            setSelection(conditionValues.indexOf(row["condition"]).coerceAtLeast(0))
        }
        val rooms = db.rows("rooms")
        val room = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf(getString(R.string.unassigned)) + rooms.map { it["name"].orEmpty() })
            setSelection((rooms.indexOfFirst { it["id"] == row["room_id"] } + 1).coerceAtLeast(0))
        }
        val purchaseDate = field(getString(R.string.purchase_date_hint)).apply { setText(row["purchase_date"].orEmpty()) }
        val price = field(getString(R.string.purchase_price)).apply { setText(row["price"].orEmpty()) }
        val serial = field(getString(R.string.serial_hint)).apply { setText(row["serial_number"].orEmpty()) }
        val warrantyProvider = field(getString(R.string.warranty_provider)).apply { setText(row["warranty_provider"].orEmpty()) }
        val warrantyExpiry = field(getString(R.string.warranty_expiry_hint)).apply { setText(row["warranty_expiry"].orEmpty()) }
        val notes = field(getString(R.string.notes)).apply { setText(row["notes"].orEmpty()) }
        val box = LinearLayout(this).apply {
            orientation = 1; setPadding(dp(18), 0, dp(18), 0)
            listOf<View>(name, category, quantity, condition, room, purchaseDate, price, serial, warrantyProvider, warrantyExpiry, notes).forEach { addView(it) }
        }
        showDialog(getString(R.string.edit_inventory_item), box) {
            val purchase = purchaseDate.text.toString().trim()
            val expiry = warrantyExpiry.text.toString().trim()
            if (name.text.isNotBlank() && (purchase.isBlank() || validDate(purchase)) && (expiry.isBlank() || validDate(expiry))) {
                val selectedRoom = rooms.getOrNull(room.selectedItemPosition - 1)
                db.update("items", row["id"]!!.toLong(), ContentValues().apply {
                    put("name", name.text.toString().trim())
                    put("category", category.text.toString().trim())
                    put("quantity", quantity.text.toString().toIntOrNull()?.coerceIn(1, 100000) ?: 1)
                    put("condition", conditionValues[condition.selectedItemPosition])
                    if (selectedRoom != null) put("room_id", selectedRoom["id"]!!.toLong()) else putNull("room_id")
                    put("purchase_date", purchase)
                    put("price", price.text.toString().trim())
                    put("serial_number", serial.text.toString().trim())
                    put("warranty_provider", warrantyProvider.text.toString().trim())
                    put("warranty_expiry", expiry)
                    put("notes", notes.text.toString().trim())
                })
            } else if (purchase.isNotBlank() && !validDate(purchase)) {
                Toast.makeText(this, getString(R.string.invalid_purchase_date), Toast.LENGTH_LONG).show()
            } else if (expiry.isNotBlank() && !validDate(expiry)) {
                Toast.makeText(this, getString(R.string.invalid_warranty_date), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun editTask(row: Map<String, String>) {
        val title = field(getString(R.string.task_title)).apply { setText(row["title"].orEmpty()) }
        val dueDate = field(getString(R.string.due_date_hint)).apply { setText(row["due_date"].orEmpty()) }
        val repeatValues = listOf("Once", "Daily", "Weekly")
        val repeat = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf(getString(R.string.repeat_once), getString(R.string.repeat_daily), getString(R.string.repeat_weekly)))
            setSelection(repeatValues.indexOf(row["repeat"]).coerceAtLeast(0))
        }
        val notes = field(getString(R.string.notes)).apply { setText(row["notes"].orEmpty()) }
        val box = LinearLayout(this).apply {
            orientation = 1; setPadding(dp(18), 0, dp(18), 0)
            addView(title); addView(dueDate); addView(repeat); addView(notes)
        }
        AlertDialog.Builder(this).setTitle(getString(R.string.edit_maintenance_task)).setView(box)
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                if (title.text.isNotBlank() && validDate(dueDate.text.toString().trim())) {
                    db.update("maintenance", row["id"]!!.toLong(), ContentValues().apply {
                        put("title", title.text.toString().trim())
                        put("due_date", dueDate.text.toString().trim())
                        put("repeat", repeatValues[repeat.selectedItemPosition])
                        put("notes", notes.text.toString())
                    })
                    ReminderScheduler.sync(this, db.rows("maintenance"))
                } else Toast.makeText(this, getString(R.string.invalid_due_date), Toast.LENGTH_LONG).show()
                render()
            }.setNegativeButton(getString(R.string.cancel), null).show()
    }

    private fun validDate(value: String): Boolean = DateInput.isValid(value)

    private fun backupMenu() {
        AlertDialog.Builder(this).setTitle(getString(R.string.backup_data))
            .setItems(arrayOf(getString(R.string.export_backup), getString(R.string.import_backup))) { _, index ->
                val intent = if (index == 0) Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, getString(R.string.backup_filename))
                else Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE)
                startActivityForResult(intent, if (index == 0) 10 else 11)
            }.show()
    }

    @Deprecated("Activity result API migration can follow")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            if (requestCode == 10) contentResolver.openOutputStream(uri)?.use { it.write(db.exportBackup().toByteArray()) }
            else if (requestCode == 11) {
                val raw = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return
                val previousTaskIds = db.rows("maintenance").mapNotNull { it["id"]?.toLongOrNull() }.toSet()
                db.importBackup(raw)
                val restoredTasks = db.rows("maintenance")
                val restoredTaskIds = restoredTasks.mapNotNull { it["id"]?.toLongOrNull() }.toSet()
                (previousTaskIds - restoredTaskIds).forEach { ReminderScheduler.cancel(this, it) }
                ReminderScheduler.sync(this, restoredTasks)
                render()
                Toast.makeText(this, getString(R.string.backup_restored), Toast.LENGTH_LONG).show()
            }
        } catch (error: Exception) {
            Toast.makeText(this, getString(R.string.backup_error, error.message), Toast.LENGTH_LONG).show()
        }
    }
}
