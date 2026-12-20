package com.arhome.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What apps publish for the TV home screen through Android's TvProvider: the "Watch next" row
 * (continue watching, next episode) and their channels of preview programs. This is what other
 * launchers read; it needs android.permission.READ_TV_LISTINGS (install.sh grants it).
 * Apps that only publish through Google's Engage SDK (Plex, for example) are not visible here:
 * Engage data can only be read by Google-signed apps.
 */
final class TvContent {
    static final String PERM = "android.permission.READ_TV_LISTINGS";
    private static final Uri WATCH_NEXT = Uri.parse("content://android.media.tv/watch_next_program");
    private static final Uri PREVIEW = Uri.parse("content://android.media.tv/preview_program");
    private static final Uri CHANNELS = Uri.parse("content://android.media.tv/channel");
    private static final int PER_CHANNEL = 12;
    private static final String[] COLS = {"package_name", "channel_id", "title", "episode_title", "season_display_number",
            "episode_display_number", "last_playback_position_millis", "duration_millis", "intent_uri", "poster_art_uri", "thumbnail_uri", "poster_art_aspect_ratio"};

    static final class Entry {
        String title, subtitle, image;
        long positionMs, durationMs;
        boolean portrait;       // poster is 2:3 / 3:4
        Intent intent;
    }

    static final class Section {
        String name;                       // null = the app's "Watch next" entries
        final List<Entry> entries = new ArrayList<>();
    }

    private TvContent() {}

    /** Watch next has no channel_id column. */
    private static String[] wnCols() {
        String[] r = new String[COLS.length - 1];
        for (int i = 0, j = 0; i < COLS.length; i++) if (!"channel_id".equals(COLS[i])) r[j++] = COLS[i];
        return r;
    }

    static boolean allowed(Context c) {
        return c.checkSelfPermission(PERM) == PackageManager.PERMISSION_GRANTED;
    }

    /** True if {@code pkg} has anything in Watch next or in its channels. */
    static boolean has(Context c, String pkg) {
        if (!allowed(c)) return false;
        return count(c, WATCH_NEXT, pkg) > 0 || count(c, PREVIEW, pkg) > 0;
    }

    private static int count(Context c, Uri uri, String pkg) {
        // TvProvider rejects selections from non-system apps, so filter here
        try (Cursor cur = c.getContentResolver().query(uri, new String[]{"package_name"}, null, null, null)) {
            while (cur != null && cur.moveToNext()) if (pkg.equals(cur.getString(0))) return 1;
            return 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /** Watch next first (most recent), then one section per channel, in the app's channel order. */
    static List<Section> forPackage(Context c, String pkg) {
        List<Section> out = new ArrayList<>();
        if (!allowed(c)) return out;
        Section next = new Section();
        try (Cursor cur = c.getContentResolver().query(WATCH_NEXT, wnCols(), null, null,
                "last_engagement_time_utc_millis DESC")) {
            while (cur != null && cur.moveToNext()) {
                if (!pkg.equals(str(cur, "package_name"))) continue;
                Entry e = entry(c, cur);
                if (e != null) next.entries.add(e);
            }
        } catch (Exception ignored) {}
        if (!next.entries.isEmpty()) out.add(next);

        Map<Long, Section> byChannel = new LinkedHashMap<>();
        try (Cursor cur = c.getContentResolver().query(CHANNELS, new String[]{"_id", "display_name", "package_name"},
                null, null, null)) {
            while (cur != null && cur.moveToNext()) {
                if (!pkg.equals(cur.getString(2))) continue;
                Section s = new Section();
                s.name = cur.getString(1);
                byChannel.put(cur.getLong(0), s);
            }
        } catch (Exception ignored) {}
        try (Cursor cur = c.getContentResolver().query(PREVIEW, COLS, null, null, "weight DESC")) {
            int chCol = cur == null ? -1 : cur.getColumnIndex("channel_id");
            while (cur != null && cur.moveToNext()) {
                if (!pkg.equals(cur.getString(0))) continue;
                Section s = byChannel.get(cur.getLong(chCol));
                if (s == null || s.entries.size() >= PER_CHANNEL) continue;
                Entry e = entry(c, cur);
                if (e != null) s.entries.add(e);
            }
        } catch (Exception ignored) {}
        for (Section s : byChannel.values()) if (!s.entries.isEmpty()) out.add(s);
        return out;
    }

    private static Entry entry(Context c, Cursor cur) {
        String uri = str(cur, "intent_uri");
        String title = str(cur, "title");
        if (uri == null || title == null) return null;
        Entry e = new Entry();
        e.title = title;
        try { e.intent = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME); } catch (Exception ex) { return null; }
        e.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        String season = str(cur, "season_display_number"), episode = str(cur, "episode_display_number"), epTitle = str(cur, "episode_title");
        StringBuilder sub = new StringBuilder();
        if (episode != null) {
            sub.append(season != null ? c.getString(R.string.episode_code_str, season, episode) : c.getString(R.string.episode_only, episode));
        }
        if (epTitle != null && !epTitle.equals(title)) { if (sub.length() > 0) sub.append(" · "); sub.append(epTitle); }
        e.subtitle = sub.length() == 0 ? null : sub.toString();
        e.image = str(cur, "poster_art_uri");
        if (e.image == null) e.image = str(cur, "thumbnail_uri");
        long ar = lng(cur, "poster_art_aspect_ratio");   // TvContractCompat: 0=16:9 1=3:2 2=4:3 3=1:1 4=2:3 5=MOVIE_POSTER
        e.portrait = ar == 4 || ar == 5;
        e.positionMs = lng(cur, "last_playback_position_millis");
        e.durationMs = lng(cur, "duration_millis");
        return e;
    }

    private static String str(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        if (i < 0 || c.isNull(i)) return null;
        String s = c.getString(i);
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }

    private static long lng(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        return i < 0 || c.isNull(i) ? 0 : c.getLong(i);
    }

    static void open(Context c, Entry e) {
        try { c.startActivity(e.intent); } catch (Exception ex) {
            android.widget.Toast.makeText(c, R.string.cw_play_error, android.widget.Toast.LENGTH_LONG).show();
        }
    }
}
