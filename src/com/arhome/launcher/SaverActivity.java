package com.arhome.launcher;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** "Screensaver" entry in the app lists: hands over to Home, which starts it at once or counts down. */
public class SaverActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        startActivity(new Intent(this, HomeActivity.class).putExtra("start_saver", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
        overridePendingTransition(0, 0);
    }
}
