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
                body.addView(label("Your home at a glance", 21f, true))
                body.addView(label("Rooms: ${db.rows("rooms").size}   Items: ${db.rows("items").size}   Tasks: ${db.rows("maintenance").size}", 16f, true))
                body.addView(label("Upcoming maintenance", 18f, true))
                db.rows("maintenance").filter { it["done"] != "1" }.take(5).forEach {
                    body.addView(label("• ${it["title"]} — ${it["due_date"]}"))
                }
                body.addView(button("＋ Add item") { page = "items"; render() })
            }
            "rooms" -> {
                body.addView(label("Rooms", 21f, true))
                body.addView(button("＋ Add room") { addRoom() })
                showRows("rooms")
            }
            "items" -> {
                body.addView(label("Household inventory", 21f, true))
                body.addView(button("＋ Add item") { addItem() })
                showRows("items")
            }
            else -> {
                body.addView(label("Maintenance planner", 21f, true))
                body.addView(button("＋ Add task") { addTask() })
                db.rows("maintenance").forEach { row ->
                    val line = LinearLayout(this).apply { orientation = 0; gravity = Gravity.CENTER_VERTICAL }
                    line.addView(label((if (row["done"] == "1") "✓ " else "□ ") + row["title"] + "\n" + row["due_date"] + " · " + row["repeat"]), LinearLayout.LayoutParams(0, -2, 1f))
                    line.addView(button(if (row["done"] == "1") "Undo" else "Done") {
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
                val roomName = db.rows("rooms").firstOrNull { it["id"] == row["room_id"] }?.get("name") ?: "Unassigned"
                buildString {
                    append("Qty ${row["quantity"]} · ${row["condition"]} · ${row["category"]}")
                    append(" · ${roomName}")
                    if (!row["serial_number"].isNullOrBlank()) append("\nSerial: ${row["serial_number"]}")
                    if (!row["warranty_provider"].isNullOrBlank() || !row["warranty_expiry"].isNullOrBlank()) {
                        append("\nWarranty: ${row["warranty_provider"]} · ${row["warranty_expiry"]}")
                    }
                }
            }
            line.addView(LinearLayout(this).apply {
                orientation = 1
                addView(label(row["name"].orEmpty(), 16f, true))
                addView(label(details, 12f))
            }, LinearLayout.LayoutParams(0, -2, 1f))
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
        val name = field("Room name")
        val notes = field("Notes")
        val box = LinearLayout(this).apply { orientation = 1; setPadding(dp(18), 0, dp(18), 0); addView(name); addView(notes) }
        showDialog("New room", box) {
            if (name.text.isNotBlank()) db.add("rooms", ContentValues().apply {
                put("name", name.text.toString().trim()); put("notes", notes.text.toString())
            })
        }
    }

    private fun addItem() {
        val name = field("Item name")
        val category = field("Category")
        val quantity = field("Quantity").apply { setText("1"); inputType = 2 }
        val condition = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Good", "Fair", "Needs repair"))
        }
        val rooms = db.rows("rooms")
        val roomOptions = listOf("Unassigned") + rooms.map { it["name"].orEmpty() }
        val room = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, roomOptions)
        }
        val purchaseDate = field("Purchase date YYYY-MM-DD")
        val price = field("Purchase price")
        val serial = field("Serial number / model")
        val warrantyProvider = field("Warranty provider")
        val warrantyExpiry = field("Warranty expiry YYYY-MM-DD")
        val notes = field("Notes")
        val box = LinearLayout(this).apply {
            orientation = 1; setPadding(dp(18), 0, dp(18), 0)
            listOf<View>(name, category, quantity, condition, room, purchaseDate, price, serial, warrantyProvider, warrantyExpiry, notes).forEach { addView(it) }
        }
        showDialog("New inventory item", box) {
            val expiry = warrantyExpiry.text.toString().trim()
            if (name.text.isNotBlank() && (expiry.isBlank() || validDate(expiry))) {
                val selectedRoom = rooms.getOrNull(room.selectedItemPosition - 1)
                db.add("items", ContentValues().apply {
                    put("name", name.text.toString().trim())
                    put("category", category.text.toString().trim())
                    put("quantity", quantity.text.toString().toIntOrNull()?.coerceIn(1, 100000) ?: 1)
                    put("condition", condition.selectedItem.toString())
                    if (selectedRoom != null) put("room_id", selectedRoom["id"]!!.toLong())
                    put("purchase_date", purchaseDate.text.toString().trim())
                    put("price", price.text.toString().trim())
                    put("serial_number", serial.text.toString().trim())
                    put("warranty_provider", warrantyProvider.text.toString().trim())
                    put("warranty_expiry", expiry)
                    put("notes", notes.text.toString().trim())
                })
            } else if (expiry.isNotBlank()) {
                Toast.makeText(this, "Use warranty date YYYY-MM-DD", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun addTask() {
        val title = field("Task title")
        val dueDate = field("Due date YYYY-MM-DD")
        val repeat = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Once", "Daily", "Weekly"))
        }
        val notes = field("Notes")
        val box = LinearLayout(this).apply {
            orientation = 1; setPadding(dp(18), 0, dp(18), 0)
            addView(title); addView(dueDate); addView(repeat); addView(notes)
        }
        AlertDialog.Builder(this).setTitle("New maintenance task").setView(box)
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                if (title.text.isNotBlank() && validDate(dueDate.text.toString())) {
                    db.add("maintenance", ContentValues().apply {
                        put("title", title.text.toString().trim()); put("due_date", dueDate.text.toString())
                        put("repeat", repeat.selectedItem.toString()); put("notes", notes.text.toString())
                    })
                    ReminderScheduler.sync(this, db.rows("maintenance"))
                } else Toast.makeText(this, "Use due date YYYY-MM-DD", Toast.LENGTH_LONG).show()
                render()
            }.setNegativeButton(getString(R.string.cancel), null).show()
    }

    private fun validDate(value: String): Boolean = DateInput.isValid(value)

    private fun backupMenu() {
        AlertDialog.Builder(this).setTitle("Backup & data")
            .setItems(arrayOf("Export backup", "Import backup")) { _, index ->
                val intent = if (index == 0) Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, "hearthlist-backup.json")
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
                Toast.makeText(this, "Backup restored", Toast.LENGTH_LONG).show()
            }
        } catch (error: Exception) {
            Toast.makeText(this, "Backup error: " + error.message, Toast.LENGTH_LONG).show()
        }
    }
}
