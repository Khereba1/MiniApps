package com.miniapps.app;

import android.content.Context;

import org.json.JSONArray;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class ItemStore {
    private final Context ctx;
    private final File storeFile;

    public ItemStore(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.storeFile = new File(ctx.getFilesDir(), "items.json");
    }

    public synchronized List<Item> list() {
        ArrayList<Item> out = new ArrayList<>();
        try {
            if (!storeFile.exists()) return out;
            byte[] b = new byte[(int) storeFile.length()];
            FileInputStream in = new FileInputStream(storeFile);
            int r = in.read(b); in.close();
            JSONArray arr = new JSONArray(new String(b, 0, Math.max(r, 0), StandardCharsets.UTF_8));
            for (int i = 0; i < arr.length(); i++) out.add(Item.fromJson(arr.getJSONObject(i)));
        } catch (Exception ignored) {}
        return out;
    }

    public synchronized void save(List<Item> items) {
        try {
            JSONArray arr = new JSONArray();
            for (Item it : items) arr.put(it.toJson());
            FileOutputStream os = new FileOutputStream(storeFile);
            os.write(arr.toString().getBytes(StandardCharsets.UTF_8));
            os.close();
        } catch (Exception ignored) {}
    }

    public synchronized Item add(Item it) {
        List<Item> items = list();
        if (it.id == null || it.id.isEmpty()) it.id = newId();
        it.addedAt = System.currentTimeMillis();
        items.add(it);
        save(items);
        return it;
    }

    public synchronized void remove(String id) {
        List<Item> items = list();
        for (int i = 0; i < items.size(); i++) if (items.get(i).id.equals(id)) { items.remove(i); break; }
        save(items);
        deleteRecursive(itemDir(id));
    }

    public synchronized Item get(String id) {
        for (Item it : list()) if (it.id.equals(id)) return it;
        return null;
    }

    public synchronized void touchOpened(String id) {
        List<Item> items = list();
        for (Item it : items) if (it.id.equals(id)) it.lastOpenedAt = System.currentTimeMillis();
        save(items);
    }

    public synchronized void rename(String id, String name, String label) {
        List<Item> items = list();
        for (Item it : items) if (it.id.equals(id)) { it.name = name; it.label = label; }
        save(items);
    }

    public static String newId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    public File itemDir(String id) {
        return new File(ctx.getFilesDir(), "items/" + id);
    }

    public static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) { File[] kids = f.listFiles(); if (kids != null) for (File k : kids) deleteRecursive(k); }
        f.delete();
    }

    public static long dirSize(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long s = 0; File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) s += dirSize(k);
        return s;
    }
}
