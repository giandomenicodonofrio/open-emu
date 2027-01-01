package io.openemu.mobile;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ScrollView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Runs in :ps2, not the library/player process. No game execution. */
public final class Ps2ProbeActivity extends Activity {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private TextView report;
    private Button run;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (!BuildConfig.DEBUG || !BuildConfig.EXPERIMENTAL_PS2) { finish(); return; }
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int p = (int)(24 * getResources().getDisplayMetrics().density);
        content.setPadding(p,p,p,p);
        TextView title = new TextView(this);
        title.setText("PlayStation 2 diagnostics");
        title.setTextSize(24);
        content.addView(title);
        report = new TextView(this);
        report.setText("Experimental ARM64 core. Checks native loading and init/deinit only. No BIOS, graphics or game execution.");
        content.addView(report);
        run = new Button(this);
        run.setText("Run initialization probe");
        run.setOnClickListener(v -> execute());
        content.addView(run);
        Button close = new Button(this);
        close.setText("Close");
        close.setOnClickListener(v -> finish());
        content.addView(close);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        setContentView(scroll);
    }
    private void execute() {
        run.setEnabled(false);
        report.setText("Running native diagnostic…");
        final android.content.Context app = getApplicationContext();
        WORKER.execute(() -> {
            String result;
            try { result = Ps2NativeProbe.initialize(app); }
            catch (Exception | LinkageError e) { result = "Probe failed: " + e.getMessage(); }
            final String message = result;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                report.setText(message);
                run.setEnabled(true);
            });
        });
    }
}
