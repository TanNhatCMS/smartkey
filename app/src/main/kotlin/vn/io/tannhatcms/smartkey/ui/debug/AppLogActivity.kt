package vn.io.tannhatcms.smartkey.ui.debug

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.log.AppLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Viewer for [AppLog]: app events, errors and crashes; auto-refreshes. */
class AppLogActivity : AppCompatActivity() {

    private lateinit var adapter: LogAdapter
    private lateinit var emptyView: View
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            adapter.reload()
            updateEmpty()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_log)
        findViewById<View>(R.id.button_back).setOnClickListener { finish() }
        findViewById<View>(R.id.btn_clear).setOnClickListener {
            AppLog.clear()
            adapter.reload()
            updateEmpty()
        }
        findViewById<View>(R.id.btn_share).setOnClickListener { share() }
        adapter = LogAdapter()
        val list = findViewById<RecyclerView>(R.id.log_list)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        emptyView = findViewById(R.id.log_empty)
        updateEmpty()
    }

    private fun share() {
        val text = AppLog.exportText()
        if (text.isEmpty()) return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.applog_title))
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.applog_share)))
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
        private var items: List<AppLog.Entry> = emptyList()
        private val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())

        fun reload() {
            items = AppLog.snapshot().asReversed() // newest first
            notifyDataSetChanged()
        }

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val level: TextView = v.findViewById(R.id.log_dir)
            val time: TextView = v.findViewById(R.id.log_time)
            val tag: TextView = v.findViewById(R.id.log_note)
            val msg: TextView = v.findViewById(R.id.log_hex)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_ble_log, parent, false)
            return VH(v)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val e = items[position]
            holder.level.text = e.level.name
            holder.time.text = fmt.format(Date(e.time))
            holder.tag.text = e.tag
            holder.msg.text = e.msg
        }
    }
}
