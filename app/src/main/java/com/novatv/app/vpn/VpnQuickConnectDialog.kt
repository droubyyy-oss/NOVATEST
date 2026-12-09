package com.novatv.app.vpn

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.novatv.app.R
import com.novatv.app.databinding.DialogVpnQuickConnectBinding
import kotlinx.coroutines.launch

class VpnQuickConnectDialog(
    private val activity: AppCompatActivity,
    private val vpnPermissionLauncher: ActivityResultLauncher<Intent>
) {
    private var dialog: Dialog? = null
    private var serverListExpanded = false

    fun show() {
        val d = Dialog(activity, R.style.Theme_VpnDialog)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val b = DialogVpnQuickConnectBinding.inflate(LayoutInflater.from(activity))
        d.setContentView(b.root)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        b.btnVpnClose.setOnClickListener { d.dismiss() }

        populateServers(b)

        b.layoutServerSelector.setOnClickListener {
            serverListExpanded = !serverListExpanded
            b.scrollServerList.visibility = if (serverListExpanded) View.VISIBLE else View.GONE
            b.imgChevron.rotation = if (serverListExpanded) 180f else 0f
        }

        b.btnVpnAction.setOnClickListener {
            val current = VpnManager.state.value
            if (current.status == VpnStatus.CONNECTED || current.status == VpnStatus.CONNECTING) {
                VpnManager.disconnect(activity)
            } else {
                val prep = VpnManager.prepareVpnIntent(activity)
                if (prep != null) {
                    vpnPermissionLauncher.launch(prep)
                } else {
                    VpnManager.connect(activity)
                }
            }
        }

        val job = activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                VpnManager.state.collect { state ->
                    renderState(b, state)
                }
            }
        }

        d.setOnDismissListener {
            job.cancel()
            dialog = null
        }

        dialog = d
        d.show()
    }

    private fun populateServers(b: DialogVpnQuickConnectBinding) {
        b.layoutServerListContainer.removeAllViews()
        val inflater = LayoutInflater.from(activity)
        VpnManager.servers.forEach { server ->
            val row = inflater.inflate(R.layout.item_vpn_server, b.layoutServerListContainer, false) as LinearLayout
            val imgFlag = row.findViewById<ImageView>(R.id.imgItemFlag)
            val tvName = row.findViewById<TextView>(R.id.tvItemName)
            val tvRec = row.findViewById<TextView>(R.id.tvItemRecommended)
            imgFlag.setImageResource(server.flagRes)
            tvName.text = server.name
            tvRec.visibility = if (server.recommended) View.VISIBLE else View.GONE
            row.setOnClickListener {
                VpnManager.selectServer(activity, server)
                serverListExpanded = false
                b.scrollServerList.visibility = View.GONE
                b.imgChevron.rotation = 0f
            }
            b.layoutServerListContainer.addView(row)
        }
    }

    private fun renderState(b: DialogVpnQuickConnectBinding, state: VpnUiState) {
        b.imgServerFlag.setImageResource(state.server.flagRes)
        b.tvServerName.text = state.server.name

        when (state.status) {
            VpnStatus.DISCONNECTED -> {
                b.pbVpnLoading.visibility = View.GONE
                b.imgVpnActionIcon.visibility = View.VISIBLE
                b.tvVpnStatusTitle.text = "غير متصل"
                b.tvVpnStatusTitle.setTextColor(Color.parseColor("#FFEF4444"))
                b.tvVpnStatusSub.text = "انقر على الزر بالأسفل للاتصال الفوري وتجاوز الحجب"
                b.tvVpnActionText.text = "اتصال فوري (Connect)"
                b.viewVpnStatusDot.setBackgroundResource(R.drawable.bg_vpn_status_dot)
            }
            VpnStatus.CONNECTING -> {
                b.pbVpnLoading.visibility = View.VISIBLE
                b.imgVpnActionIcon.visibility = View.GONE
                b.tvVpnStatusTitle.text = "جاري الاتصال..."
                b.tvVpnStatusTitle.setTextColor(Color.parseColor("#FF38BDF8"))
                b.tvVpnStatusSub.text = state.message.ifBlank { "جاري تأمين الاتصال عبر WireGuard..." }
                b.tvVpnActionText.text = "إلغاء الاتصال"
            }
            VpnStatus.CONNECTED -> {
                b.pbVpnLoading.visibility = View.GONE
                b.imgVpnActionIcon.visibility = View.VISIBLE
                b.tvVpnStatusTitle.text = "متصل • محمي"
                b.tvVpnStatusTitle.setTextColor(Color.parseColor("#FF22C55E"))
                b.tvVpnStatusSub.text = state.message.ifBlank { "الاتصال مشفر ومفتوح لتجاوز حجب المصادر" }
                b.tvVpnActionText.text = "قطع الاتصال (Disconnect)"
                b.viewVpnStatusDot.setBackgroundResource(R.drawable.bg_badge_connected)
            }
            VpnStatus.ERROR -> {
                b.pbVpnLoading.visibility = View.GONE
                b.imgVpnActionIcon.visibility = View.VISIBLE
                b.tvVpnStatusTitle.text = "فشل الاتصال"
                b.tvVpnStatusTitle.setTextColor(Color.parseColor("#FFEF4444"))
                b.tvVpnStatusSub.text = state.message.ifBlank { "تعذر بدء نفق VPN، جرّب خادماً آخر" }
                b.tvVpnActionText.text = "إعادة المحاولة"
                b.viewVpnStatusDot.setBackgroundResource(R.drawable.bg_vpn_status_dot)
            }
        }
    }
}
