package vn.io.tannhatcms.smartkey.ui.debug

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.CompoundButton
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.ble.BleLogStore
import vn.io.tannhatcms.smartkey.log.LogShareUtil
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Viewer for the BLE traffic recorded in [BleLogStore]; auto-refreshes while open. */
class BleLogActivity : AppCompatActivity() {

    private lateinit var adapter: LogAdapter
    private lateinit var emptyView: View
    private lateinit var heartbeatSummary: TextView
    private var showDetails = false
    private var showHeartbeat = false
    private val viewPrefs by lazy { getSharedPreferences("ble_log_view", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            reload()
            updateEmpty()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ble_log)
        findViewById<View>(R.id.button_back).setOnClickListener { finish() }
        findViewById<View>(R.id.btn_clear).setOnClickListener {
            BleLogStore.clear()
            reload()
            updateEmpty()
        }
        findViewById<View>(R.id.btn_share).setOnClickListener { share() }
        adapter = LogAdapter()
        val list = findViewById<RecyclerView>(R.id.log_list)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        emptyView = findViewById(R.id.log_empty)
        heartbeatSummary = findViewById(R.id.blelog_heartbeat_summary)
        showDetails = viewPrefs.getBoolean("details", false)
        showHeartbeat = viewPrefs.getBoolean("heartbeat", false)
        findViewById<CompoundButton>(R.id.blelog_details).apply {
            isChecked = showDetails
            setOnCheckedChangeListener { _, value ->
                showDetails = value
                viewPrefs.edit().putBoolean("details", value).apply()
                reload()
                updateEmpty()
            }
        }
        findViewById<CompoundButton>(R.id.blelog_heartbeat).apply {
            isChecked = showHeartbeat
            setOnCheckedChangeListener { _, value ->
                showHeartbeat = value
                viewPrefs.edit().putBoolean("heartbeat", value).apply()
                reload()
                updateEmpty()
            }
        }
        reload()
        updateEmpty()
    }

    private fun reload() {
        adapter.reload(showHeartbeat, showDetails)
        heartbeatSummary.text = getString(R.string.blelog_heartbeat_count, BleLogStore.heartbeatCount())
    }

    private fun share() {
        LogShareUtil.shareTextAsFile(
            this,
            "ble-log",
            getString(R.string.blelog_title),
            BleLogStore.exportText(showHeartbeat, showDetails)
        )
    }

    private fun updateEmpty() {
        emptyView.visibility = if (adapter.itemCount == 0) View.VISIBLE else View.GONE
    }

    override fun onResume() {
        super.onResume()
        refresh.run()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(refresh)
    }

    private class LogAdapter : RecyclerView.Adapter<LogAdapter.VH>() {
        private var items: List<BleLogStore.Entry> = emptyList()
        private var detail = false
        private val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())

        fun reload(includeHeartbeat: Boolean, showDetails: Boolean) {
            val next = BleLogStore.snapshot(includeHeartbeat).asReversed()
            if (items == next && detail == showDetails) return
            items = next
            detail = showDetails
            notifyDataSetChanged()
        }

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val dir: TextView = v.findViewById(R.id.log_dir)
            val time: TextView = v.findViewById(R.id.log_time)
            val note: TextView = v.findViewById(R.id.log_note)
            val hex: TextView = v.findViewById(R.id.log_hex)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_ble_log, parent, false)
            return VH(v)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val e = items[position]
            holder.dir.text = e.dir
            holder.time.text = fmt.format(Date(e.time))
            holder.note.text = e.note
            holder.hex.visibility = if (detail) View.VISIBLE else View.GONE
            holder.hex.text = if (detail) e.safePayload ?: e.hex else ""
        }
    }
}
