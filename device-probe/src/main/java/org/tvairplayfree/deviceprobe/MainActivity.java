// SPDX-License-Identifier: GPL-3.0-only
package org.tvairplayfree.deviceprobe;

import android.Manifest;
import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity implements SurfaceHolder.Callback {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final List<String> codecNames = new ArrayList<String>();
    private Report report = new Report();
    private TextView summary;
    private TextView status;
    private SurfaceView preview;
    private LinearLayout actions;
    private Button cancelButton;
    private Button codecButton;
    private volatile DecodeRunner runner;
    private volatile boolean busy;
    private volatile boolean destroyed;
    private String selectedCodec;
    private boolean surfaceReady;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(16), dp(24), dp(16));
        setContentView(root);
        TextView title = text("电视设备检测  /  阶段一", 26);
        root.addView(title);
        TextView note = text("方向键选择 · 确认键操作 · 返回键取消测试\n这里只检测设备与本地 H.264 样片；尚未实现 AirPlay。", 16);
        note.setTextColor(getResources().getColor(R.color.muted));
        root.addView(note);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        content.addView(actions);
        Button refresh = button("重新检测系统与网络", new View.OnClickListener() {
            @Override public void onClick(View view) { collect(); }
        });
        codecButton = button("解码器：系统默认（可选择）", new View.OnClickListener() {
            @Override public void onClick(View view) { chooseCodec(); }
        });
        for (int i = 0; i < DecodeRunner.ASSETS.length; i++) {
            final String asset = DecodeRunner.ASSETS[i];
            button("播放测试  " + asset, new View.OnClickListener() {
                @Override public void onClick(View view) { decode(asset); }
            });
        }
        button("保存检测报告（TXT + JSON）", new View.OnClickListener() {
            @Override public void onClick(View view) { save(); }
        });
        button("开源许可与检测说明", new View.OnClickListener() {
            @Override public void onClick(View view) { showLicense(); }
        });
        cancelButton = button("取消当前测试", new View.OnClickListener() {
            @Override public void onClick(View view) { cancel(); }
        });
        cancelButton.setEnabled(false);
        status = text("准备检测…", 18);
        status.setPadding(0, dp(12), 0, dp(12));
        content.addView(status);
        preview = new SurfaceView(this);
        preview.setContentDescription("H.264 本地测试画面；请观察移动图案是否正常");
        preview.getHolder().addCallback(this);
        content.addView(preview, new LinearLayout.LayoutParams(-1, dp(216)));
        summary = text("", 17);
        summary.setPadding(0, dp(16), 0, dp(24));
        content.addView(summary);
        refresh.requestFocus();
        collect();
    }
    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
    private TextView text(String label, int size) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextSize(size);
        view.setTextColor(getResources().getColor(R.color.foreground));
        return view;
    }
    private Button button(String label, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(18);
        b.setTextColor(getResources().getColor(R.color.foreground));
        b.setMinHeight(dp(52));
        b.setPadding(dp(16), dp(10), dp(16), dp(10));
        b.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
        b.setBackgroundResource(R.drawable.button_background);
        b.setOnClickListener(listener);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8);
        actions.addView(b, params);
        return b;
    }
    private void setBusy(boolean value) {
        busy = value;
        for (int i = 0; i < actions.getChildCount(); i++) { actions.getChildAt(i).setEnabled(!value); }
        cancelButton.setEnabled(value && runner != null);
        if (value && runner != null) { cancelButton.requestFocus(); }
        if (value) { getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); }
        else { getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); }
    }
    private void collect() {
        if (busy) { return; }
        status.setText("正在读取系统、网络和解码器信息…");
        setBusy(true);
        worker.execute(new Runnable() {
            @Override public void run() {
                try {
                    List<String> names = new ArrayList<String>();
                    DeviceCollector.collect(getApplicationContext(), report, names);
                    synchronized (codecNames) { codecNames.clear(); codecNames.addAll(names); }
                } catch (Exception error) { report.error("collection", error); }
                post(new Runnable() {
                    @Override public void run() {
                        setBusy(false);
                        summary.setText(report.text());
                        status.setText("信息读取完成。解码能力声明不等于实测通过；请依次运行三个样片。\n每次测试后会单独询问画面是否正常。");
                    }
                });
            }
        });
    }
    private void chooseCodec() {
        final List<String> names = new ArrayList<String>();
        names.add("系统默认");
        synchronized (codecNames) { names.addAll(codecNames); }
        new AlertDialog.Builder(this).setTitle("选择本地样片解码器")
            .setItems(names.toArray(new String[names.size()]), new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface dialog, int which) {
                    selectedCodec = which == 0 ? null : names.get(which);
                    codecButton.setText(getString(R.string.codec_choice, names.get(which)));
                }
            }).setNegativeButton("返回", null).show();
    }
    private void decode(final String asset) {
        if (busy) { return; }
        if (!surfaceReady || !preview.getHolder().getSurface().isValid()) {
            status.setText(R.string.surface_unavailable); return;
        }
        runner = new DecodeRunner();
        final DecodeRunner current = runner;
        final String requested = selectedCodec;
        status.setText(getString(R.string.playing_sample, asset));
        setBusy(true);
        preview.getParent().requestChildFocus(preview, preview);
        worker.execute(new Runnable() {
            @Override public void run() {
                final Map<String, Object> result = current.run(getApplicationContext(), preview.getHolder().getSurface(), asset, requested);
                final int index = report.addTest(result);
                post(new Runnable() {
                    @Override public void run() {
                        runner = null;
                        setBusy(false);
                        summary.setText(report.text());
                        status.setText(getString(R.string.sample_result, asset, result.get("automaticStatus"),
                            result.get("outputFrames"), result.get("inputSamples"), result.get("elapsedMs")));
                        if (!isFinishing()) {
                            new AlertDialog.Builder(MainActivity.this).setTitle(asset + " 实际画面")
                                .setMessage("是否看到了正常的彩色移动图案？自动结果仅表示解码输出，不证明画面正确。")
                                .setPositiveButton("画面正常", observation(index, Report.PASS))
                                .setNegativeButton("黑屏或异常", observation(index, Report.FAIL))
                                .setNeutralButton("未观察 / 无法判断", observation(index, Report.UNKNOWN)).show();
                        }
                    }
                });
            }
        });
    }
    private DialogInterface.OnClickListener observation(final int index, final String value) {
        return new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface dialog, int which) {
                report.observe(index, value);
                summary.setText(report.text());
            }
        };
    }
    private void showLicense() {
        StringBuilder text = new StringBuilder("电视设备检测 0.1.0\n免费、无广告、无统计；仅检测本地设备与样片，不提供 AirPlay 接收。\n\n");
        try {
            java.io.Reader reader = new java.io.InputStreamReader(getAssets().open("LICENSE.txt"), "UTF-8");
            try {
                char[] buffer = new char[4096];
                int count;
                while ((count = reader.read(buffer)) != -1) { text.append(buffer, 0, count); }
            } finally { reader.close(); }
        } catch (Exception error) { text.append("GPL-3.0-only；读取许可失败：").append(error); }
        new AlertDialog.Builder(this).setTitle("GPLv3 开源许可")
            .setMessage(text.toString()).setPositiveButton("返回", null).show();
    }
    private void cancel() {
        DecodeRunner current = runner;
        if (current != null) { current.cancel(); status.setText("正在取消并释放解码器…"); }
    }
    private void save() {
        if (busy) { return; }
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT <= 28 && !hasStoragePermission()) {
            requestStoragePermission(); return;
        }
        setBusy(true);
        status.setText("正在保存报告…");
        worker.execute(new Runnable() {
            @Override public void run() {
                String filename = "device-probe-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
                String message;
                try {
                    File folder;
                    if (Build.VERSION.SDK_INT <= 28 && Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
                        folder = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "TVAirPlayFree");
                    } else {
                        folder = getExternalFilesDir(null);
                        if (folder == null) { folder = getFilesDir(); }
                    }
                    try { writePair(folder, filename); }
                    catch (Exception error) {
                        report.error("public export; using private fallback", error);
                        folder = getFilesDir();
                        writePair(folder, filename);
                    }
                    message = "已保存 TXT 与 JSON：\n" + folder.getAbsolutePath() + "/" + filename
                        + "\n若文件管理器不能访问此路径，请拍摄下方屏幕结果。";
                } catch (Exception error) {
                    report.error("save report", error);
                    message = "保存失败：" + error + "\n屏幕结果仍保留，可拍照反馈。";
                }
                final String done = message;
                post(new Runnable() {
                    @Override public void run() { setBusy(false); status.setText(done); summary.setText(report.text()); }
                });
            }
        });
    }
    private void writePair(File folder, String name) throws Exception {
        if (!folder.exists() && !folder.mkdirs()) { throw new java.io.IOException("Cannot create " + folder); }
        write(new File(folder, name + ".json"), report.json());
        write(new File(folder, name + ".txt"), report.text());
    }
    private static void write(File file, String value) throws Exception {
        OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(file), "UTF-8");
        try { writer.write(value); } finally { writer.close(); }
    }
    @TargetApi(23) private boolean hasStoragePermission() {
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }
    @TargetApi(23) private void requestStoragePermission() {
        requestPermissions(new String[] {Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 1) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) { save(); }
            else { status.setText("存储权限未授予，屏幕结果仍可拍照反馈。"); }
        }
    }
    private void post(final Runnable task) {
        runOnUiThread(new Runnable() {
            @Override public void run() { if (!destroyed && !isFinishing()) { task.run(); } }
        });
    }
    @Override public void onBackPressed() { if (busy) { cancel(); } else { super.onBackPressed(); } }
    @Override protected void onPause() { cancel(); super.onPause(); }
    @Override protected void onDestroy() { destroyed = true; cancel(); worker.shutdown(); super.onDestroy(); }
    @Override public void surfaceCreated(SurfaceHolder holder) { surfaceReady = true; }
    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) { surfaceReady = true; }
    @Override public void surfaceDestroyed(SurfaceHolder holder) { surfaceReady = false; cancel(); }
}
