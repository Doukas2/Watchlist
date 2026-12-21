package com.watchlist.app;

import android.content.Intent;
import android.net.Uri;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;

@CapacitorPlugin(name = "ShareTarget")
public class ShareTargetPlugin extends Plugin {

    private JSObject read(Intent intent) {
        JSObject out = new JSObject();
        if (intent == null) return out;
        String action = intent.getAction();
        if (!Intent.ACTION_SEND.equals(action) && !Intent.ACTION_SEND_MULTIPLE.equals(action)) return out;
        String text = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (text != null) out.put("text", text);
        ArrayList<Uri> uris = new ArrayList<Uri>();
        if (Intent.ACTION_SEND.equals(action)) {
            Uri u = (Uri) intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) uris.add(u);
        } else {
            ArrayList<Uri> list = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (list != null) uris.addAll(list);
        }
        JSArray files = new JSArray();
        int n = 0;
        for (Uri u : uris) {
            try {
                File f = new File(getContext().getCacheDir(), "shared_" + System.currentTimeMillis() + "_" + n + ".img");
                n++;
                InputStream in = getContext().getContentResolver().openInputStream(u);
                OutputStream o = new FileOutputStream(f);
                byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) > 0) {
                    o.write(buf, 0, r);
                }
                o.close();
                in.close();
                files.put(f.getAbsolutePath());
            } catch (Exception e) {
                // skip this file
            }
        }
        if (files.length() > 0) out.put("files", files);
        return out;
    }

    @PluginMethod
    public void getShared(PluginCall call) {
        JSObject o = read(getActivity().getIntent());
        getActivity().setIntent(new Intent());
        call.resolve(o);
    }

    @Override
    protected void handleOnNewIntent(Intent intent) {
        super.handleOnNewIntent(intent);
        JSObject o = read(intent);
        if (o.length() > 0) {
            notifyListeners("shared", o, true);
        }
    }
}
