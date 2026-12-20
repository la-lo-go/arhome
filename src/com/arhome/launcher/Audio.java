package com.arhome.launcher;

import android.content.Context;
import android.content.Intent;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/**
 * Audio outputs. Android TV routes media to the most recently connected "personal" output
 * (Bluetooth, USB or wired headphones) and falls back to HDMI, which on the Pocket TV is the glasses.
 */
final class Audio {
    private Audio() {}

    private static int rank(int type) {
        switch (type) {
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
            case AudioDeviceInfo.TYPE_BLE_HEADSET:
            case AudioDeviceInfo.TYPE_BLE_SPEAKER: return 5;
            case AudioDeviceInfo.TYPE_USB_HEADSET:
            case AudioDeviceInfo.TYPE_USB_DEVICE: return 4;
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
            case AudioDeviceInfo.TYPE_WIRED_HEADSET: return 3;
            case AudioDeviceInfo.TYPE_HDMI:
            case AudioDeviceInfo.TYPE_HDMI_ARC:
            case AudioDeviceInfo.TYPE_HDMI_EARC: return 2;
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER: return 1;
            default: return 0;
        }
    }

    /** Media outputs worth showing, best (= active) first. */
    static List<AudioDeviceInfo> outputs(Context c) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        List<AudioDeviceInfo> out = new ArrayList<>();
        List<Integer> seenHdmi = new ArrayList<>();
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            int r = rank(d.getType());
            if (r == 0) continue;
            if (r == 2) { if (!seenHdmi.isEmpty()) continue; seenHdmi.add(1); }
            int i = 0;
            while (i < out.size() && rank(out.get(i).getType()) >= r) i++;
            out.add(i, d);
        }
        // TV boxes report a "built-in speaker" that doesn't exist: only show it when it's the sole output
        if (out.size() > 1 && rank(out.get(out.size() - 1).getType()) == 1) out.remove(out.size() - 1);
        return out;
    }

    static String name(Context c, AudioDeviceInfo d) {
        int r = rank(d.getType());
        if (r == 2) return Glasses.present(c) ? c.getString(R.string.out_glasses) : c.getString(R.string.out_hdmi);
        if (r == 1) return c.getString(R.string.out_speaker);
        CharSequence n = d.getProductName();
        if (n != null && n.length() > 0 && !n.toString().equals(android.os.Build.MODEL)) return n.toString();
        return c.getString(r == 5 ? R.string.bluetooth : R.string.out_headphones);
    }

    /** Where sound goes now, for the status bar: 0 = default (glasses/HDMI/speaker), 1 = Bluetooth, 2 = wired/USB headphones. */
    static int route(Context c) {
        List<AudioDeviceInfo> o = outputs(c);
        if (o.isEmpty()) return 0;
        int r = rank(o.get(0).getType());
        return r == 5 ? 1 : (r == 4 || r == 3) ? 2 : 0;
    }

    static String currentOutput(Context c) {
        List<AudioDeviceInfo> o = outputs(c);
        return o.isEmpty() ? "—" : name(c, o.get(0));
    }

    static int icon(AudioDeviceInfo d) {
        switch (rank(d.getType())) {
            case 5: return IconView.BT;
            case 4: case 3: return IconView.HEADPHONES;
            case 2: return IconView.HELP; // glasses / HDMI display
            default: return IconView.SPEAKER;
        }
    }

    /** Bluetooth screens differ per vendor: try the known ones in order. */
    static void openAccessories(Context c, boolean pair) {
        Intent pairI = new Intent("com.google.android.intent.action.CONNECT_INPUT");
        Intent vendor = new Intent("com.nes.intent.action.ACCESSORIES");
        Intent std = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
        Intent all = new Intent(Settings.ACTION_SETTINGS);
        if (pair) start(c, pairI, vendor, std, all);
        else start(c, vendor, std, pairI, all);
    }

    static void start(Context c, Intent... candidates) {
        for (Intent i : candidates) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (i.resolveActivity(c.getPackageManager()) == null) continue;
            try { c.startActivity(i); return; } catch (Exception ignored) {}
        }
    }
}
