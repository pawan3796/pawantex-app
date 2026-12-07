package com.pawantex.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.util.Base64;
import androidx.core.content.FileProvider;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;

/**
 * Pawan Tex native bridge.
 * - shareImages: sends any number of photos to WhatsApp in ONE share (no 10-photo browser limit).
 * - getShared: hands photos shared INTO the app (WhatsApp → Share → Pawan Tex) to the web page.
 */
@CapacitorPlugin(name = "PtShare")
public class PtSharePlugin extends Plugin {
    private static final List<String> pending = new ArrayList<>();
    private static PtSharePlugin inst;

    @Override
    public void load() {
        inst = this;
    }

    /** Reads photos from a SEND / SEND_MULTIPLE intent. Returns true if any were taken. */
    static boolean take(Activity a, Intent i) {
        if (i == null) return false;
        String act = i.getAction();
        ArrayList<Uri> us = new ArrayList<>();
        try {
            if (Intent.ACTION_SEND.equals(act)) {
                Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM);
                if (u != null) us.add(u);
            } else if (Intent.ACTION_SEND_MULTIPLE.equals(act)) {
                ArrayList<Uri> l = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
                if (l != null) us.addAll(l);
            }
        } catch (Exception e) {
            return false;
        }
        if (us.isEmpty()) return false;
        synchronized (pending) {
            for (Uri u : us) {
                try (InputStream in = a.getContentResolver().openInputStream(u)) {
                    if (in == null) continue;
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                    pending.add(Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP));
                } catch (Exception ignored) {
                }
            }
        }
        i.setAction(null); // don't read the same share twice
        return true;
    }

    static void notifyJs() {
        if (inst != null) inst.notifyListeners("shared", new JSObject());
    }

    @PluginMethod
    public void getShared(PluginCall call) {
        JSArray arr = new JSArray();
        synchronized (pending) {
            for (String s : pending) arr.put(s);
            pending.clear();
        }
        JSObject r = new JSObject();
        r.put("images", arr);
        call.resolve(r);
    }

    private boolean installed(String pkg) {
        try {
            getContext().getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    @PluginMethod
    public void shareImages(PluginCall call) {
        JSArray imgs = call.getArray("images");
        if (imgs == null || imgs.length() == 0) {
            call.reject("No photos");
            return;
        }
        try {
            File dir = new File(getContext().getCacheDir(), "ptshare");
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) f.delete();
            dir.mkdirs();
            ArrayList<Uri> uris = new ArrayList<>();
            String auth = getContext().getPackageName() + ".fileprovider";
            for (int k = 0; k < imgs.length(); k++) {
                JSONObject o = imgs.getJSONObject(k);
                String name = o.optString("name", "photo" + (k + 1) + ".jpg").replaceAll("[^A-Za-z0-9._-]", "_");
                byte[] b = Base64.decode(o.getString("data"), Base64.DEFAULT);
                File f = new File(dir, (k + 1000) + "_" + name);
                try (FileOutputStream fo = new FileOutputStream(f)) {
                    fo.write(b);
                }
                uris.add(FileProvider.getUriForFile(getContext(), auth, f));
            }
            Intent send = new Intent(uris.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
            send.setType("image/jpeg");
            if (uris.size() == 1) send.putExtra(Intent.EXTRA_STREAM, uris.get(0));
            else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            boolean wa = installed("com.whatsapp"), wab = installed("com.whatsapp.w4b");
            Intent launch;
            if (wa ^ wab) { // exactly one WhatsApp → open it straight away
                send.setPackage(wa ? "com.whatsapp" : "com.whatsapp.w4b");
                launch = send;
            } else {
                launch = Intent.createChooser(send, "Send designs");
                launch.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }
            try {
                getActivity().startActivity(launch);
            } catch (ActivityNotFoundException e) {
                send.setPackage(null);
                getActivity().startActivity(Intent.createChooser(send, "Send designs"));
            }
            JSObject r = new JSObject();
            r.put("count", uris.size());
            call.resolve(r);
        } catch (Exception e) {
            call.reject("Could not send: " + e.getMessage());
        }
    }
}
