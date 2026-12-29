package com.vud.standalone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_PICK_IMG = 1001;

    private int colorDanger;
    private int colorSuccess;

    private static final String KEY_LOG = "vud_log";
    private static final String KEY_IMG = "vud_img";
    private static final String PREFS = "vud_settings";
    private static final String KEY_LAST_IMG = "last_img";

    // 日志缓冲放在静态字段里：Activity 因旋转/配置变化重建时不会丢日志
    private static String sLogBuffer = "";

    private VudManager manager;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView tvChip, tvModeChip, tvStatus, tvMode, tvMount, tvLog, tvRootWarn;
    private TextView tvImgName, tvImgPath, btnClearLog, btnRefresh;
    private View vDot;
    private MdSwitch cbVud, cbMount;
    private RadioGroup rgMode;
    private RadioButton rbRw, rbRo;
    private RadioGroup rgSize, rgFs;
    private Button btnCreate, btnPick, btnToggle;
    private ImageButton btnTheme;

    private boolean busy = false;
    private String currentImg = "";

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(ThemePrefs.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        colorDanger = getColor(R.color.error);
        colorSuccess = getColor(R.color.success);
        manager = new VudManager(this);

        tvChip = (TextView) findViewById(R.id.tv_chip);
        tvModeChip = (TextView) findViewById(R.id.tv_mode_chip);
        tvStatus = (TextView) findViewById(R.id.tv_status);
        tvMode = (TextView) findViewById(R.id.tv_mode);
        tvMount = (TextView) findViewById(R.id.tv_mount);
        tvLog = (TextView) findViewById(R.id.tv_log);
        tvRootWarn = (TextView) findViewById(R.id.tv_root_warn);
        tvImgName = (TextView) findViewById(R.id.tv_img_name);
        tvImgPath = (TextView) findViewById(R.id.tv_img_path);
        btnClearLog = (TextView) findViewById(R.id.btn_clear_log);
        vDot = findViewById(R.id.v_dot);
        cbVud = (MdSwitch) findViewById(R.id.cb_vud);
        cbMount = (MdSwitch) findViewById(R.id.cb_mount);
        rgMode = (RadioGroup) findViewById(R.id.rg_mode);
        rbRw = (RadioButton) findViewById(R.id.rb_rw);
        rbRo = (RadioButton) findViewById(R.id.rb_ro);
        rgSize = (RadioGroup) findViewById(R.id.rg_size);
        rgFs = (RadioGroup) findViewById(R.id.rg_fs);
        btnCreate = (Button) findViewById(R.id.btn_create);
        btnPick = (Button) findViewById(R.id.btn_pick);
        btnRefresh = (TextView) findViewById(R.id.btn_refresh);
        btnToggle = (Button) findViewById(R.id.btn_toggle);
        btnTheme = (ImageButton) findViewById(R.id.btn_theme);

        if (savedInstanceState != null) {
            String savedLog = savedInstanceState.getString(KEY_LOG, "");
            if (!TextUtils.isEmpty(savedLog)) sLogBuffer = savedLog;
            String savedImg = savedInstanceState.getString(KEY_IMG, "");
            if (!TextUtils.isEmpty(savedImg)) currentImg = savedImg;
        }
        if (TextUtils.isEmpty(currentImg)) {
            currentImg = loadLastImg();
        }
        tvLog.setText(sLogBuffer.isEmpty() ? "等待操作…" : sLogBuffer);

        updateImageUi();

        cbVud.setOnCheckedChangeListener(new MdSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(MdSwitch buttonView, boolean isChecked) {
                if (busy) return;
                if (isChecked) {
                    if (TextUtils.isEmpty(currentImg)) {
                        cbVud.setChecked(false);
                        toast("请先选择一个 .img 镜像文件");
                        return;
                    }
                    doSetVud(true);
                } else {
                    doSetVud(false);
                }
            }
        });

        rgMode.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                if (busy) return;
                if (cbVud.isChecked()) {
                    doSetVud(true);
                }
            }
        });

        cbMount.setOnCheckedChangeListener(new MdSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(MdSwitch buttonView, boolean isChecked) {
                if (busy) return;
                if (isChecked) {
                    if (TextUtils.isEmpty(currentImg)) {
                        cbMount.setChecked(false);
                        toast("请先选择一个 .img 镜像文件");
                        return;
                    }
                    doMount(true, currentImg);
                } else {
                    doMount(false, currentImg);
                }
            }
        });

        btnTheme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showThemeDialog();
            }
        });
        btnPick.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickImage();
            }
        });
        btnRefresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refreshStatus();
            }
        });
        btnClearLog.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sLogBuffer = "";
                tvLog.setText("等待操作…");
            }
        });
        btnCreate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                createImage();
            }
        });
        btnToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (busy) return;
                if (cbVud.isChecked()) {
                    doSetVud(false);
                } else {
                    if (TextUtils.isEmpty(currentImg)) {
                        toast("请先选择一个 .img 镜像文件");
                        return;
                    }
                    doSetVud(true);
                }
            }
        });

        // 解压 assets 并刷新状态
        new Thread(new Runnable() {
            @Override
            public void run() {
                manager.extractAssets();
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        refreshStatus();
                    }
                });
            }
        }).start();
    }

    private void showThemeDialog() {
        final String[] items = {"跟随系统", "浅色", "深色"};
        new AlertDialog.Builder(this)
                .setTitle("外观模式")
                .setSingleChoiceItems(items, ThemePrefs.getMode(this), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        if (ThemePrefs.getMode(MainActivity.this) != which) {
                            ThemePrefs.setMode(MainActivity.this, which);
                            recreate();
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void pickImage() {
        String start = "/sdcard";
        if (!TextUtils.isEmpty(currentImg)) {
            File parent = new File(currentImg).getParentFile();
            if (parent != null && parent.isDirectory()) start = parent.getAbsolutePath();
        }
        Intent intent = new Intent(this, FilePickerActivity.class);
        intent.putExtra(FilePickerActivity.EXTRA_START_DIR, start);
        startActivityForResult(intent, REQ_PICK_IMG);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_IMG && resultCode == RESULT_OK && data != null) {
            String path = data.getStringExtra(FilePickerActivity.EXTRA_RESULT_PATH);
            if (!TextUtils.isEmpty(path)) {
                currentImg = path;
                saveLastImg(path);
                updateImageUi();
                toast("已选择: " + new File(path).getName());
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (manager != null) refreshStatus();
    }

    private void refreshStatus() {
        if (busy) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final VudManager.Status st = manager.getStatus();
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        applyStatus(st);
                    }
                });
            }
        }).start();
    }

    private void applyStatus(VudManager.Status st) {
        tvRootWarn.setVisibility(st.rootOk ? View.GONE : View.VISIBLE);

        tvStatus.setText(st.rootOk
                ? (st.supported ? st.statusText : "当前设备不支持虚拟U盘（未找到 mass_storage 功能）")
                : "无 Root 权限");

        boolean active = st.running;
        setDotColor(active ? colorSuccess : colorDanger);
        tvStatus.setTextColor(active ? colorSuccess : colorDanger);

        // 顶部状态胶囊
        tvChip.setText(active ? "● 运行中" : "● 未启动");
        setChipColor(active ? getColor(R.color.chip_on) : getColor(R.color.chip_off));

        if (!TextUtils.isEmpty(st.imgFile)) {
            if (!st.imgFile.equals(currentImg)) {
                currentImg = st.imgFile;
                saveLastImg(currentImg);
            }
            updateImageUi();
        }

        boolean ro = "ro".equals(st.mode);
        if (rbRo.isChecked() != ro) {
            setRadioSilently(ro);
        }
        tvMode.setText("当前模式: " + (ro ? "只读 (ro)" : "读写 (rw)"));
        tvModeChip.setText(ro ? "只读模式" : "读写模式");

        boolean mounted = !TextUtils.isEmpty(st.mountFlag);
        tvMount.setText(TextUtils.isEmpty(st.mountInfo) ? "可把 IMG 镜像挂载到本地进行读写" : st.mountInfo);
        tvMount.setTextColor(mounted ? colorSuccess : getColor(R.color.onSurfaceVariant));

        setCheckedSilently(cbVud, active);
        setCheckedSilently(cbMount, mounted);

        btnToggle.setText(active ? "关闭虚拟U盘" : "启动虚拟U盘");
    }

    private void setRadioSilently(boolean ro) {
        boolean prev = busy;
        busy = true;
        rbRo.setChecked(ro);
        rbRw.setChecked(!ro);
        busy = prev;
    }

    private void setCheckedSilently(MdSwitch cb, boolean checked) {
        if (cb.isChecked() == checked) return;
        boolean prev = busy;
        busy = true;
        cb.setChecked(checked);
        busy = prev;
    }

    private void setDotColor(int color) {
        if (vDot.getBackground() instanceof GradientDrawable) {
            GradientDrawable d = (GradientDrawable) vDot.getBackground().mutate();
            d.setColor(color);
        }
    }

    private void setChipColor(int color) {
        if (tvChip.getBackground() instanceof GradientDrawable) {
            GradientDrawable d = (GradientDrawable) tvChip.getBackground().mutate();
            d.setColor(color);
        }
    }

    private void updateImageUi() {
        if (!TextUtils.isEmpty(currentImg) && !new File(currentImg).exists()) {
            currentImg = "";
            saveLastImg("");
        }
        if (TextUtils.isEmpty(currentImg)) {
            tvImgName.setText("未选择镜像");
            tvImgName.setTextColor(getColor(R.color.onSurface));
            tvImgPath.setText("点击下方按钮选择 .img 文件");
        } else {
            tvImgName.setText(new File(currentImg).getName());
            tvImgName.setTextColor(getColor(R.color.primary));
            tvImgPath.setText(currentImg);
        }
    }

    private String selectedMode() {
        return rbRo.isChecked() ? "ro" : "rw";
    }

    private void doSetVud(final boolean on) {
        if (busy) return;
        final String mode = selectedMode();
        final String img = currentImg;
        setBusy(true, on ? "正在启动虚拟U盘…" : "正在关闭虚拟U盘…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final VudManager.Result r = manager.setVud(on, mode, img);
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        appendLog(r.output);
                        setBusy(false, null);
                        if (!r.ok) toast("操作失败，请查看日志");
                        refreshStatus();
                    }
                });
            }
        }).start();
    }

    private void doMount(final boolean on, final String img) {
        if (busy) return;
        setBusy(true, on ? "正在挂载镜像…" : "正在卸载镜像…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final VudManager.Result r = manager.mountImage(on, img);
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        appendLog(r.output);
                        setBusy(false, null);
                        if (!r.ok) toast("操作失败，请查看日志");
                        refreshStatus();
                    }
                });
            }
        }).start();
    }

    private void createImage() {
        if (busy) return;
        final int sizeGb = selectedSizeGb();
        final int fsPos = selectedFsPos();
        final String fs = fsPos == 0 ? "exfat" : (fsPos == 1 ? "fat32" : "none");

        new AlertDialog.Builder(this)
                .setTitle("生成镜像")
                .setMessage("将在 /sdcard 下创建 " + sizeGb + " GB 的镜像文件，格式: "
                        + (fsPos == 0 ? "exFAT" : fsPos == 1 ? "FAT32" : "不格式化")
                        + "。\n\n注意：文件实际占用空间会随写入增长（稀疏文件）。")
                .setNegativeButton("取消", null)
                .setPositiveButton("生成", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        setBusy(true, "正在生成镜像，请稍候…");
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                final VudManager.Result r = manager.createImage(sizeGb, fs);
                                handler.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        appendLog(r.output);
                                        setBusy(false, null);
                                        String img = r.kv.get("VUD_IMG");
                                        if (r.ok && !TextUtils.isEmpty(img)) {
                                            currentImg = img;
                                            saveLastImg(img);
                                            updateImageUi();
                                            toast("镜像生成成功");
                                        } else if (!r.ok) {
                                            toast("镜像生成失败，请查看日志");
                                        }
                                    }
                                });
                            }
                        }).start();
                    }
                })
                .show();
    }

    private void setBusy(boolean b, String msg) {
        busy = b;
        btnCreate.setEnabled(!b);
        btnPick.setEnabled(!b);
        btnToggle.setEnabled(!b);
        btnRefresh.setEnabled(!b);
        btnRefresh.setAlpha(b ? 0.4f : 1f);
        btnClearLog.setAlpha(b ? 0.4f : 1f);
        cbVud.setEnabled(!b);
        cbMount.setEnabled(!b);
        rbRw.setEnabled(!b);
        rbRo.setEnabled(!b);
        if (b && msg != null) {
            appendLog("> " + msg);
        }
    }

    private void appendLog(String text) {
        if (TextUtils.isEmpty(text)) return;
        String cur = sLogBuffer;
        String line = "[" + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + "] " + text.trim();
        String next = cur.isEmpty() ? line : cur + "\n" + line;
        if (next.length() > 12000) next = next.substring(next.length() - 12000);
        sLogBuffer = next;
        tvLog.setText(next);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_LOG, sLogBuffer);
        outState.putString(KEY_IMG, currentImg);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private void saveLastImg(String path) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_LAST_IMG, path == null ? "" : path).apply();
    }

    private String loadLastImg() {
        String p = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_LAST_IMG, "");
        if (!TextUtils.isEmpty(p) && new File(p).exists()) return p;
        return "";
    }

    private int selectedSizeGb() {
        int id = rgSize.getCheckedRadioButtonId();
        if (id == R.id.rb_size_1) return 1;
        if (id == R.id.rb_size_2) return 2;
        if (id == R.id.rb_size_8) return 8;
        if (id == R.id.rb_size_16) return 16;
        if (id == R.id.rb_size_32) return 32;
        if (id == R.id.rb_size_64) return 64;
        return 1;
    }

    private int selectedFsPos() {
        int id = rgFs.getCheckedRadioButtonId();
        if (id == R.id.rb_fs_fat32) return 1;
        if (id == R.id.rb_fs_none) return 2;
        return 0;
    }
}
