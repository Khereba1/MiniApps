package com.miniapps.app;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class BackupManager {
    // Directories that are safe and useful to carry: imported files, metadata,
    // web storage (cookies/localStorage per profile). Caches are skipped.
    private static final String[] SKIP = {"cache", "code_cache", "no_backup", "shader_cache"};

    public static void exportAll(Context ctx, Uri dest) throws Exception {
        File root = ctx.getDataDir();
        OutputStream os = ctx.getContentResolver().openOutputStream(dest, "w");
        if (os == null) throw new Exception("cannot open destination");
        ZipOutputStream z = new ZipOutputStream(os);
        byte[] buf = new byte[16384];
        zipDir(root, root, z, buf);
        z.close();
    }

    private static void zipDir(File root, File dir, ZipOutputStream z, byte[] buf) throws Exception {
        File[] kids = dir.listFiles();
        if (kids == null) return;
        for (File f : kids) {
            String rel = root.toURI().relativize(f.toURI()).getPath();
            if (f.isDirectory()) {
                String name = f.getName();
                boolean skip = false;
                for (String s : SKIP) if (s.equals(name)) { skip = true; break; }
                if (!skip) zipDir(root, f, z, buf);
            } else {
                ZipEntry e = new ZipEntry(rel);
                z.putNextEntry(e);
                try (FileInputStream in = new FileInputStream(f)) {
                    int n; while ((n = in.read(buf)) > 0) z.write(buf, 0, n);
                } catch (Exception ignored) { /* locked db files etc. */ }
                z.closeEntry();
            }
        }
    }

    public static void importAll(Context ctx, Uri src) throws Exception {
        File root = ctx.getDataDir();
        String rootPath = root.getCanonicalPath() + File.separator;
        InputStream is = ctx.getContentResolver().openInputStream(src);
        if (is == null) throw new Exception("cannot open backup");
        ZipInputStream z = new ZipInputStream(is);
        byte[] buf = new byte[16384];
        ZipEntry e;
        while ((e = z.getNextEntry()) != null) {
            if (e.isDirectory()) continue;
            File out = new File(root, e.getName());
            if (!out.getCanonicalPath().startsWith(rootPath)) continue; // zip-slip guard
            File parent = out.getParentFile();
            if (parent != null) parent.mkdirs();
            try (OutputStream fos = new java.io.FileOutputStream(out)) {
                int n; while ((n = z.read(buf)) > 0) fos.write(buf, 0, n);
            }
            z.closeEntry();
        }
        z.close();
    }
}
