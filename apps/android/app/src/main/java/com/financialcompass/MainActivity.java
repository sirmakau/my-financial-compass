package com.financialcompass;

import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        TextView versionView = findViewById(R.id.text_version);
        versionView.setText(getString(R.string.version_format, readVersionName()));
    }

    private String readVersionName() {
        try {
            String versionName = getPackageManager()
                    .getPackageInfo(getPackageName(), 0)
                    .versionName;
            return versionName != null ? versionName : getString(R.string.version_unknown);
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return getString(R.string.version_unknown);
        }
    }
}
