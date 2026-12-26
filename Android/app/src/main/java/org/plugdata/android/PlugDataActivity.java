package org.plugdata.android;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public class PlugDataActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setSustainedPerformanceMode(true);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }
}
