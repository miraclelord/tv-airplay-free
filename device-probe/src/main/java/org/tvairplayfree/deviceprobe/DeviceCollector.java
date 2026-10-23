// SPDX-License-Identifier: GPL-3.0-only
package org.tvairplayfree.deviceprobe;

import android.content.Context;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import java.io.BufferedReader;
import java.io.FileReader;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class DeviceCollector {
    private DeviceCollector() { }
    @SuppressWarnings("deprecation")
    public static void collect(Context context, Report report, List<String> codecNames) {
        Map<String, Object> device = Report.map();
        device.put("manufacturer", Build.MANUFACTURER);
        device.put("brand", Build.BRAND);
        device.put("model", Build.MODEL);
        device.put("hardware", Build.HARDWARE);
        device.put("androidRelease", Build.VERSION.RELEASE);
        device.put("apiLevel", Build.VERSION.SDK_INT);
        device.put("display", Build.DISPLAY);
        report.put("device", device);
        Map<String, Object> cpu = Report.map();
        cpu.put("abi", Build.CPU_ABI);
        cpu.put("abi2", Build.CPU_ABI2);
        cpu.put("availableProcessors", Runtime.getRuntime().availableProcessors());
        try {
            BufferedReader reader = new BufferedReader(new FileReader("/proc/cpuinfo"));
            try {
                StringBuilder info = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null && info.length() < 12000) {
                    // Do not collect CPU serial numbers.
                    if (!line.toLowerCase(java.util.Locale.US).startsWith("serial")) { info.append(line).append('\n'); }
                }
                cpu.put("cpuInfo", info.toString());
                cpu.put("neonStatus", "Inspect Features/flags; absence or unreadable data is not proof of no NEON");
            } finally { reader.close(); }
        } catch (Exception error) { cpu.put("cpuInfo", Report.UNKNOWN); report.error("cpuinfo", error); }
        report.put("cpu", cpu);
        collectNetwork(context, report);
        List<Object> codecs = new ArrayList<Object>();
        try {
            for (int i = 0; i < MediaCodecList.getCodecCount(); i++) {
                try {
                    MediaCodecInfo info = MediaCodecList.getCodecInfoAt(i);
                    if (info.isEncoder()) { continue; }
                    for (String type : info.getSupportedTypes()) {
                        if (!"video/avc".equalsIgnoreCase(type)) { continue; }
                        Map<String, Object> entry = Report.map();
                        entry.put("name", info.getName());
                        entry.put("mime", type);
                        entry.put("evidence", "DECLARED_CAPABILITY_ONLY");
                        entry.put("hardwareAcceleration", Report.UNKNOWN);
                        codecNames.add(info.getName());
                        try {
                            MediaCodecInfo.CodecCapabilities caps = info.getCapabilitiesForType(type);
                            List<Object> profiles = new ArrayList<Object>();
                            for (MediaCodecInfo.CodecProfileLevel profile : caps.profileLevels) {
                                Map<String, Object> pair = Report.map();
                                pair.put("profile", profile.profile);
                                pair.put("level", profile.level);
                                profiles.add(pair);
                            }
                            List<Object> colors = new ArrayList<Object>();
                            for (int color : caps.colorFormats) { colors.add(color); }
                            entry.put("profileLevels", profiles);
                            entry.put("colorFormats", colors);
                        } catch (Exception error) {
                            entry.put("capabilityQueryStatus", Report.FAIL);
                            report.error("codec capabilities: " + info.getName(), error);
                        }
                        codecs.add(entry);
                    }
                } catch (Exception error) { report.error("codec index " + i, error); }
            }
        } catch (Exception error) { report.error("codec enumeration", error); }
        report.put("codecs", codecs);
    }
    @SuppressWarnings("deprecation")
    private static void collectNetwork(Context context, Report report) {
        Map<String, Object> network = Report.map();
        network.put("airPlayDiscovery", Report.NOT_RUN);
        network.put("note", "IP address and multicast flags do not verify mDNS packet delivery");
        try {
            ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo active = manager == null ? null : manager.getActiveNetworkInfo();
            network.put("connected", active != null && active.isConnected());
            network.put("connectionType", active == null ? "NONE" : active.getTypeName());
        } catch (Exception error) { report.error("connectivity", error); }
        List<Object> interfaces = new ArrayList<Object>();
        try {
            java.util.Enumeration<NetworkInterface> enumeration = NetworkInterface.getNetworkInterfaces();
            if (enumeration != null) {
                for (NetworkInterface item : Collections.list(enumeration)) {
                    Map<String, Object> entry = Report.map();
                    entry.put("name", item.getName());
                    try {
                        entry.put("up", item.isUp());
                        entry.put("loopback", item.isLoopback());
                        entry.put("supportsMulticast", item.supportsMulticast());
                    } catch (Exception error) { report.error("interface " + item.getName(), error); }
                    List<Object> addresses = new ArrayList<Object>();
                    for (InetAddress address : Collections.list(item.getInetAddresses())) { addresses.add(address.getHostAddress()); }
                    entry.put("addresses", addresses);
                    interfaces.add(entry);
                }
            }
        } catch (Exception error) { report.error("network interfaces", error); }
        network.put("interfaces", interfaces);
        WifiManager.MulticastLock lock = null;
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) { network.put("wifi", "NOT_AVAILABLE"); }
            else {
                network.put("wifiEnabled", wifi.isWifiEnabled());
                WifiInfo info = wifi.getConnectionInfo();
                if (info != null) {
                    network.put("ssid", info.getSSID());
                    network.put("rssiDbm", info.getRssi());
                    network.put("linkSpeedMbps", info.getLinkSpeed());
                }
                lock = wifi.createMulticastLock("tv-device-probe");
                lock.setReferenceCounted(false);
                lock.acquire();
                network.put("multicastLockAcquired", lock.isHeld());
            }
        } catch (Exception error) { network.put("multicastLockStatus", Report.UNKNOWN); report.error("wifi/multicast", error); }
        finally { if (lock != null && lock.isHeld()) { lock.release(); } }
        report.put("network", network);
    }
}
