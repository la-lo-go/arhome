package com.arhome.launcher;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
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

    static String currentOutput(Context c) {
        List<AudioDeviceInfo> o = outputs(c);
        return o.isEmpty() ? "—" : name(c, o.get(0));
    }

    static void showOutputs(final Context c) {
        List<AudioDeviceInfo> o = outputs(c);
        final List<String> items = new ArrayList<>();
        for (int i = 0; i < o.size(); i++) items.add((i == 0 ? "✓  " : "     ") + name(c, o.get(i)));
        final int devs = items.size();
        items.add("+  " + c.getString(R.string.pair_headphones));
        items.add("     " + c.getString(R.string.bt_devices));
        items.add("     " + c.getString(R.string.sound_settings));
        new AlertDialog.Builder(c, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.audio_output)
                .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (which < devs) return; // Android picks the newest connected output by itself
                        if (which == devs) openAccessories(c, true);
                        else if (which == devs + 1) openAccessories(c, false);
                        else start(c, new Intent(Settings.ACTION_SOUND_SETTINGS), new Intent(Settings.ACTION_SETTINGS));
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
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
