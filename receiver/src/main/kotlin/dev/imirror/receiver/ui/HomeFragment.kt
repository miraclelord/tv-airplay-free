package dev.imirror.receiver.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Color
import android.os.Bundle
import android.os.IBinder
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import dev.imirror.receiver.R
import dev.imirror.receiver.service.MirrorService
import dev.imirror.receiver.service.Protocol
import dev.imirror.receiver.service.ProtocolState
import dev.imirror.receiver.service.ServiceController
import dev.imirror.receiver.service.ServiceState
import dev.imirror.receiver.util.Logger
import dev.imirror.receiver.util.NetworkUtils
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Live receiver status, connection guide and local service controls. Derived from iMirror; see UPSTREAM-NOTICE.md. */
class HomeFragment : Fragment() {

    // Service binding — gives direct access to MirrorService StateFlows
    private var service: MirrorService? = null
    private var isBound = false
    private var observers: Job? = null

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = (binder as? MirrorService.LocalBinder)?.getService()
            isBound = true
            Logger.d("HomeFragment: bound to MirrorService")
            observeServiceState()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            isBound = false
            Logger.d("HomeFragment: unbound from MirrorService")
        }
    }

    // View references — bound in onViewCreated
    private lateinit var textDeviceName: TextView
    private lateinit var textServiceState: TextView
    private lateinit var dotServiceState: View
    private lateinit var cardAirPlay: View
    private lateinit var btnStart: Button
    private lateinit var btnStop: Button
    private lateinit var btnRestart: Button

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_home, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        bindViews(view)
        configureProtocolCards()
        configureButtons()
        showDeviceName()
        viewLifecycleOwner.lifecycleScope.launch {
            val addresses = withContext(Dispatchers.IO) {
                runCatching { java.net.NetworkInterface.getNetworkInterfaces().toList()
                    .filter { it.isUp && !it.isLoopback }.flatMap { it.inetAddresses.toList() }
                    .filterIsInstance<java.net.Inet4Address>().joinToString(" · ") { it.hostAddress.orEmpty() } }.getOrDefault("")
            }
            view.findViewById<TextView>(R.id.text_network_address).text = if (addresses.isEmpty())
                getString(R.string.room_ip_unknown) else getString(R.string.room_ip, addresses)
        }
    }

    override fun onStart() {
        super.onStart()
        // Bind to the service so we can observe its StateFlows
        val intent = Intent(requireContext(), MirrorService::class.java)
        requireContext().bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    override fun onStop() {
        super.onStop()
        observers?.cancel()
        if (isBound) {
            requireContext().unbindService(serviceConnection)
            isBound = false
        }
    }

    // ─── View Setup ──────────────────────────────────────────────────────────

    private fun bindViews(view: View) {
        textDeviceName   = view.findViewById(R.id.text_device_name)
        textServiceState = view.findViewById(R.id.text_service_state)
        dotServiceState  = view.findViewById(R.id.dot_service_state)
        cardAirPlay      = view.findViewById(R.id.card_airplay)
        btnStart         = view.findViewById(R.id.btn_start)
        btnStop          = view.findViewById(R.id.btn_stop)
        btnRestart       = view.findViewById(R.id.btn_restart)
    }

    /**
     * Sets the static content on each protocol card: icon and protocol name.
     * The dynamic parts (state, detail text) are updated when service state changes.
     */
    private fun configureProtocolCards() {
        setupCard(cardAirPlay,   R.drawable.ic_airplay,  R.string.protocol_airplay)
    }

    private fun setupCard(card: View, iconRes: Int, nameRes: Int) {
        card.findViewById<android.widget.ImageView>(R.id.img_protocol_icon)?.setImageResource(iconRes)
        card.findViewById<TextView>(R.id.text_protocol_name)?.setText(nameRes)
    }

    /**
     * Configures Start / Stop / Restart button click listeners.
     * Calls [ServiceController] which sends Intent actions to [MirrorService].
     */
    private fun configureButtons() {
        requireView().findViewById<Button>(R.id.btn_diagnostics).setOnClickListener {
            startActivity(Intent(requireContext(), dev.imirror.receiver.DiagnosticsActivity::class.java))
        }
        btnStart.setOnClickListener {
            Logger.d("User tapped Start")
            ServiceController.start(requireContext())
        }
        btnStop.setOnClickListener {
            Logger.d("User tapped Stop")
            ServiceController.stop(requireContext())
        }
        btnRestart.setOnClickListener {
            Logger.d("User tapped Restart")
            ServiceController.restart(requireContext())
        }
    }

    /**
     * Shows the device's AirPlay name on the HomeScreen so the user knows
     * what to look for in their sender's picker.
     */
    private fun showDeviceName() {
        val name = dev.imirror.receiver.settings.AppSettings.DEFAULT.effectiveDisplayName
        textDeviceName.text = getString(R.string.home_device_visible_as, name)
    }

    // ─── State Observation ───────────────────────────────────────────────────

    /**
     * Starts collecting state updates from [MirrorService].
     * Called after the service is bound. Each StateFlow is collected independently
     * so that a change in one protocol card doesn't trigger a full UI redraw.
     */
    private fun observeServiceState() {
        val svc = service ?: return
        observers?.cancel()
        observers = viewLifecycleOwner.lifecycleScope.launch {
        launch {
            svc.receiverName.collectLatest { name ->
                textDeviceName.text = getString(R.string.home_device_visible_as, name)
            }
        }

        launch {
            svc.serviceState.collectLatest { state -> updateServiceStateBadge(state) }
        }
        launch {
            svc.airPlayState.collectLatest { state -> updateProtocolCard(cardAirPlay, state) }
        }
        }
    }

    /**
     * Updates the global service state badge (top-right corner of HomeScreen).
     * Colors and text reflect whether the service is running, stopped, or restarting.
     */
    private fun updateServiceStateBadge(state: ServiceState) {
        val (textRes, colorRes) = when (state) {
            is ServiceState.Running    -> Pair(R.string.service_state_running,    R.color.status_running)
            is ServiceState.Stopped    -> Pair(R.string.service_state_stopped,    R.color.status_stopped)
            is ServiceState.Restarting -> Pair(R.string.service_state_restarting, R.color.status_transitioning)
            is ServiceState.Error      -> Pair(R.string.service_state_error,      R.color.status_stopped)
        }
        val showStart = state is ServiceState.Stopped || state is ServiceState.Error
        btnStart.visibility = if (showStart) View.VISIBLE else View.GONE
        btnStop.visibility = if (showStart) View.GONE else View.VISIBLE
        btnStart.isEnabled = showStart
        btnStop.isEnabled = state is ServiceState.Running
        btnRestart.isEnabled = state !is ServiceState.Restarting
        listOf(btnStart, btnStop, btnRestart).forEach { it.alpha = if (it.isEnabled) 1f else 0.45f }
        textServiceState.setText(textRes)
        dotServiceState.background.setTint(requireContext().getColor(colorRes))
    }

    /**
     * Updates a single protocol status card with the current [ProtocolState].
     *
     * @param state     The current state of this protocol.
     */
    private fun updateProtocolCard(card: View, state: ProtocolState) {
        val dot    = card.findViewById<View>(R.id.dot_protocol_status)
        val stateText = card.findViewById<TextView>(R.id.text_protocol_state)
        val detail = card.findViewById<TextView>(R.id.text_protocol_detail)

        val (stateRes, colorRes, detailRes) = when (state) {
            ProtocolState.DISABLED    -> Triple(R.string.protocol_state_disabled,    R.color.status_disabled,  R.string.protocol_detail_disabled)
            ProtocolState.ADVERTISING -> Triple(R.string.protocol_state_advertising, R.color.status_running,   R.string.protocol_detail_waiting)
            ProtocolState.CONNECTED   -> Triple(R.string.protocol_state_connected,   R.color.status_running,   R.string.protocol_detail_connected)
            ProtocolState.ERROR       -> Triple(R.string.protocol_state_error,       R.color.status_stopped,   R.string.protocol_detail_error)
        }

        stateText.setText(stateRes)
        detail.setText(detailRes)
        dot.background.setTint(requireContext().getColor(colorRes))
    }
}
