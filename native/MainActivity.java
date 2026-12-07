package com.pawantex.app;

import android.content.Intent;
import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(PtSharePlugin.class);
        super.onCreate(savedInstanceState);
        PtSharePlugin.take(this, getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (PtSharePlugin.take(this, intent)) PtSharePlugin.notifyJs();
    }
}
