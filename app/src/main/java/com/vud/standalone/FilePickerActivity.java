package com.vud.standalone;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 简易文件选择器：浏览目录并选择 .img 镜像文件。
 */
public class FilePickerActivity extends Activity {
    public static final String EXTRA_START_DIR = "start_dir";
    public static final String EXTRA_RESULT_PATH = "result_path";

    private static final int REQ_PERM = 2001;

    private final List<Item> items = new ArrayList<Item>();
    private ListView listView;
    private TextView tvPath, tvEmpty;
    private File currentDir;

    private static class Item {
        File file;
        boolean isDir;
        long size;
    }

    private static class Adapter extends BaseAdapter {
        private final List<Item> data;
        private final LayoutInflater inflater;

        Adapter(Context ctx, List<Item> data) {
            this.data = data;
            this.inflater = LayoutInflater.from(ctx);
        }

        @Override
        public int getCount() { return data.size(); }

        @Override
        public Object getItem(int position) { return data.get(position); }

        @Override
        public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView;
            if (v == null) {
                v = inflater.inflate(R.layout.item_file, parent, false);
            }
            Item it = data.get(position);
            ImageView icon = (ImageView) v.findViewById(R.id.iv_icon);
            TextView name = (TextView) v.findViewById(R.id.tv_name);
            TextView size = (TextView) v.findViewById(R.id.tv_size);

            name.setText(it.file.getName());
            if (it.isDir) {
                icon.setImageResource(R.drawable.ic_folder);
                size.setText("文件夹");
            } else {
                icon.setImageResource(R.drawable.ic_file);
                size.setText(formatSize(it.size));
            }
            return v;
        }
    }

    private static String formatSize(long bytes) {
        if (bytes <= 0) return "0 B";
        double v = bytes;
        String[] units = {"B", "KB", "MB", "GB", "TB"};
        int i = 0;
        while (v >= 1024 && i < units.length - 1) {
            v /= 1024;
            i++;
        }
        return String.format(Locale.US, "%.2f %s", v, units[i]);
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(ThemePrefs.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.apply(this);
        setContentView(R.layout.activity_file_picker);
        EdgeToEdge.applyInsets(findViewById(R.id.root));

        tvPath = (TextView) findViewById(R.id.tv_path);
        tvEmpty = (TextView) findViewById(R.id.tv_empty);
        listView = (ListView) findViewById(R.id.list_view);
        Button btnParent = (Button) findViewById(R.id.btn_parent);
        Button btnCancel = (Button) findViewById(R.id.btn_cancel);
        Button btnManual = (Button) findViewById(R.id.btn_manual);
        View btnBack = findViewById(R.id.btn_back);

        btnBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        btnParent.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (currentDir != null && currentDir.getParentFile() != null) {
                    loadDir(currentDir.getParentFile());
                }
            }
        });
        btnCancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        btnManual.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showManualInput();
            }
        });

        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Item it = items.get(position);
                if (it.isDir) {
                    loadDir(it.file);
                } else {
                    returnResult(it.file);
                }
            }
        });

        String start = getIntent().getStringExtra(EXTRA_START_DIR);
        if (start == null || start.isEmpty()) start = "/sdcard";
        File dir = new File(start);
        if (!dir.exists() || !dir.isDirectory()) dir = new File("/sdcard");

        if (needPermission()) {
            requestPermissions(new String[]{
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
            }, REQ_PERM);
        }
        loadDir(dir);
    }

    private boolean needPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false;
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERM) {
            if (grantResults.length == 0 || grantResults[0] != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "未授予存储权限，可能无法浏览 /sdcard", Toast.LENGTH_LONG).show();
            }
            if (currentDir != null) loadDir(currentDir);
        }
    }

    private void loadDir(File dir) {
        currentDir = dir;
        tvPath.setText(dir.getAbsolutePath());
        items.clear();

        File[] files = dir.listFiles();
        if (files != null) {
            List<Item> dirs = new ArrayList<Item>();
            List<Item> imgs = new ArrayList<Item>();
            for (File f : files) {
                if (f.getName().startsWith(".")) continue;
                if (f.isDirectory()) {
                    Item it = new Item();
                    it.file = f;
                    it.isDir = true;
                    dirs.add(it);
                } else if (f.getName().toLowerCase(Locale.US).endsWith(".img")
                        || f.getName().toLowerCase(Locale.US).endsWith(".iso")) {
                    Item it = new Item();
                    it.file = f;
                    it.isDir = false;
                    it.size = f.length();
                    imgs.add(it);
                }
            }
            Comparator<Item> cmp = new Comparator<Item>() {
                @Override
                public int compare(Item a, Item b) {
                    return a.file.getName().compareToIgnoreCase(b.file.getName());
                }
            };
            Collections.sort(dirs, cmp);
            Collections.sort(imgs, cmp);
            items.addAll(dirs);
            items.addAll(imgs);
        }

        listView.setAdapter(new Adapter(this, items));
        boolean empty = items.isEmpty();
        tvEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        listView.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void returnResult(File file) {
        Intent data = new Intent();
        data.putExtra(EXTRA_RESULT_PATH, file.getAbsolutePath());
        setResult(RESULT_OK, data);
        finish();
    }

    private void showManualInput() {
        final EditText et = new EditText(this);
        et.setHint("/sdcard/TimeVUD_xxx.img");
        et.setTextColor(getColor(R.color.onSurface));
        if (currentDir != null) {
            et.setText(new File(currentDir, "").getAbsolutePath());
        }
        new AlertDialog.Builder(this)
                .setTitle("手动输入镜像路径")
                .setView(et)
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String p = et.getText().toString().trim();
                        File f = new File(p);
                        if (f.exists() && f.isFile()) {
                            returnResult(f);
                        } else {
                            Toast.makeText(FilePickerActivity.this, "文件不存在: " + p, Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .show();
    }
}
