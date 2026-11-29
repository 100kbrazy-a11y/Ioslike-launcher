package com.ioslike.launcher;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/** The launcher's single activity: sets up the window, owns the widget host and runs the permission/photo flows. */
public class HomeActivity extends Activity {
    private static final int REQ_PICK = 1, REQ_BIND = 2, REQ_CONFIG = 3, REQ_PERM = 4;
    private static final int HOST_ID = 1024;

    private Model model;
    private HomeLayout home;
    private AppWidgetHost host;
    private AppWidgetManager awm;
    private BroadcastReceiver pkgReceiver;
    private final Runnable reload = new Runnable() {
        @Override
        public void run() {
            Apps.load(HomeActivity.this);
            home.onPackagesChanged();
        }
    };

    private AppWidgetProviderInfo pendInfo;
    private int pendId = -1, pendSx, pendSy;
    private boolean pendToday;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs.init(this);
        Ui.init(this);
        Stats.init(this);
        Icons.init(this);
        Apps.load(this);
        model = new Model();
        model.load(this);
        model.resetHistory();
        WallpaperStore.loadSaved(this);

        awm = AppWidgetManager.getInstance(this);
        host = new AppWidgetHost(this, HOST_ID);

        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        try {
            getWindow().setStatusBarColor(0);
            getWindow().setNavigationBarColor(0);
        } catch (Throwable ignored) {
        }

        home = new HomeLayout(this, model);
        home.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                home.setInsets(in.getSystemWindowInsetTop(), in.getSystemWindowInsetBottom());
                return in;
            }
        });
        setContentView(home);
        home.requestApplyInsets();

        pkgReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                Ui.H.removeCallbacks(reload);
                Ui.H.postDelayed(reload, 500);
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addAction(Intent.ACTION_PACKAGE_REPLACED);
        f.addDataScheme("package");
        registerReceiver(pkgReceiver, f);

        if (!Prefs.askedWallpaper && !WallpaperStore.hasCopy(this)) {
            home.postDelayed(new Runnable() {
                @Override
                public void run() {
                    promptWallpaper();
                }
            }, 900);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        try {
            host.startListening();
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        try {
            host.stopListening();
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        home.onReturned();
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (Intent.ACTION_MAIN.equals(i.getAction())) home.onHomePressed();
    }

    @Override
    public void onBackPressed() {
        home.onBack();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            unregisterReceiver(pkgReceiver);
        } catch (Throwable ignored) {
        }
        Ui.H.removeCallbacks(reload);
        NotifListener.changed = null;
    }

    // ------------------------------------------------------------ widgets

    View createWidgetView(Item it) {
        try {
            AppWidgetProviderInfo info = awm.getAppWidgetInfo(it.awid);
            if (info != null) {
                AppWidgetHostView v = host.createView(this, it.awid, info);
                if (v != null) return v;
            }
        } catch (Throwable ignored) {
        }
        TextView t = new TextView(this);
        t.setText("Widget unavailable");
        t.setTextColor(0xFFFFFFFF);
        t.setGravity(android.view.Gravity.CENTER);
        t.setBackgroundColor(0x44000000);
        return t;
    }

    void deleteWidget(int id) {
        try {
            host.deleteAppWidgetId(id);
        } catch (Throwable ignored) {
        }
    }

    void requestAddWidget(AppWidgetProviderInfo info, int sx, int sy, boolean today) {
        try {
            pendInfo = info;
            pendSx = sx;
            pendSy = sy;
            pendToday = today;
            pendId = host.allocateAppWidgetId();
            if (awm.bindAppWidgetIdIfAllowed(pendId, info.provider)) {
                configureOrFinish();
            } else {
                Intent i = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
                i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendId);
                i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider);
                startActivityForResult(i, REQ_BIND);
            }
        } catch (Throwable t) {
            Toast.makeText(this, "Can't add this widget", Toast.LENGTH_SHORT).show();
            abortWidget();
        }
    }

    private void configureOrFinish() {
        if (pendInfo != null && pendInfo.configure != null) {
            try {
                host.startAppWidgetConfigureActivityForResult(this, pendId, 0, REQ_CONFIG, null);
                return;
            } catch (Throwable ignored) {
            }
        }
        finishWidget();
    }

    private void finishWidget() {
        if (pendInfo == null) return;
        Item w = Item.widget(Item.W_ANDROID, pendSx, pendSy);
        w.awid = pendId;
        w.provider = pendInfo.provider.flattenToString();
        try {
            w.label = String.valueOf(pendInfo.loadLabel(getPackageManager()));
        } catch (Throwable ignored) {
        }
        pendInfo = null;
        home.addWidgetItem(w, pendToday);
    }

    private void abortWidget() {
        if (pendId >= 0) deleteWidget(pendId);
        pendId = -1;
        pendInfo = null;
    }

    // ------------------------------------------------------------ wallpaper copy

    void promptWallpaper() {
        Prefs.askedWallpaper = true;
        Prefs.save();
        ArrayList<Act> acts = new ArrayList<Act>();
        acts.add(new Act("Allow photo access", Glyphs.WALLPAPER, false, new Runnable() {
            @Override
            public void run() {
                updateWallpaperCopy();
            }
        }));
        acts.add(new Act("Choose a photo instead", Glyphs.PLUS, false, new Runnable() {
            @Override
            public void run() {
                pickPhoto();
            }
        }));
        if (!home.overlays.isEmpty()) return;
        home.addOverlay(SheetOverlay.actions(home, "Liquid Glass bends your wallpaper. The launcher keeps its own copy of it so the glass has something to refract.", acts));
    }

    void updateWallpaperCopy() {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_PERM);
            return;
        }
        WallpaperStore.copyFromSystem(this, new WallpaperStore.Callback() {
            @Override
            public void done(boolean ok) {
                if (ok) {
                    Toast.makeText(HomeActivity.this, "Wallpaper copied", Toast.LENGTH_SHORT).show();
                    home.onWallpaperChanged();
                } else {
                    offerPicker("Couldn't read the system wallpaper");
                }
            }
        });
    }

    private void offerPicker(String title) {
        ArrayList<Act> acts = new ArrayList<Act>();
        acts.add(new Act("Choose a photo", Glyphs.PLUS, false, new Runnable() {
            @Override
            public void run() {
                pickPhoto();
            }
        }));
        home.dismissAllOverlays();
        home.addOverlay(SheetOverlay.actions(home, title, acts));
    }

    void pickPhoto() {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i, REQ_PICK);
        } catch (Throwable t) {
            Toast.makeText(this, "No photo picker available", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != REQ_PERM) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) updateWallpaperCopy();
        else offerPicker("Photo access was denied");
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_PICK) {
            if (res == RESULT_OK && data != null && data.getData() != null) {
                WallpaperStore.copyFromUri(this, data.getData(), new WallpaperStore.Callback() {
                    @Override
                    public void done(boolean ok) {
                        Toast.makeText(HomeActivity.this, ok ? "Wallpaper set" : "Couldn't read that photo", Toast.LENGTH_SHORT).show();
                        if (ok) home.onWallpaperChanged();
                    }
                });
            }
        } else if (req == REQ_BIND) {
            if (res == RESULT_OK) configureOrFinish();
            else abortWidget();
        } else if (req == REQ_CONFIG) {
            if (res == RESULT_OK) finishWidget();
            else abortWidget();
        }
    }
}
