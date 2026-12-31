package vn.io.tannhatcms.smartkey

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import vn.io.tannhatcms.smartkey.R
import com.inuker.bluetooth.library.search.SearchResult
import vn.io.tannhatcms.smartkey.ble.MyApplication
import vn.io.tannhatcms.smartkey.log.AppLog

class BleAdapter(private val mDatas: List<String>) :
    RecyclerView.Adapter<BleAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val row: View = v.findViewById(R.id.button)
        val name: TextView = v.findViewById(R.id.item_name)
        val mac: TextView = v.findViewById(R.id.item_mac)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val displayedMac = mDatas[position]
        val result: SearchResult? = MyApplication.getInstance().bleDeviceHashMap[displayedMac]
        val deviceName = result?.getName()
        holder.name.text = if (deviceName.isNullOrBlank() || deviceName == "NULL") {
            holder.name.context.getString(R.string.ble_no_name)
        } else {
            deviceName
        }
        holder.mac.text = result?.getAddress() ?: mDatas[position]
        // A completed tap selects a profile; merely starting a scroll does not.
        holder.row.setOnClickListener { view ->
            val selected = holder.bindingAdapterPosition
            if (selected == RecyclerView.NO_POSITION || selected !in mDatas.indices) return@setOnClickListener
            val mac = mDatas[selected]
            if (mac != displayedMac) return@setOnClickListener
            val myApp = MyApplication.getInstance()
            myApp.connectScanResult = myApp.bleDeviceHashMap[mac]
            myApp.bindDevice(mac, holder.name.text.toString())
            Toast.makeText(
                view.context,
                view.context.resources.getString(R.string.app_bind_tip3) + mac,
                Toast.LENGTH_LONG
            ).show()
            bondDevice(mac)
        }
    }

    private fun bondDevice(deviceMac: String) {
        try {
            val bluetoothManager = MyApplication.getInstance().applicationContext
                .getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
            val bluetoothAdapter = bluetoothManager.adapter ?: return
            val mDevice = bluetoothAdapter.getRemoteDevice(deviceMac)
            if (Build.VERSION.SDK_INT >= 31 && ContextCompat.checkSelfPermission(
                    MyApplication.getInstance(), Manifest.permission.BLUETOOTH_CONNECT
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                AppLog.i("BleAdapter", "skip createBond: BLUETOOTH_CONNECT not granted")
                return
            }
            mDevice.createBond()
            MyApplication.getInstance().isShowPwdTip = false
        } catch (e: Exception) {
            AppLog.e("BleAdapter", "createBond failed mac=$deviceMac", e)
        }
    }

    override fun getItemCount(): Int = mDatas.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_ble, parent, false)
        return VH(v)
    }
}
