package com.musafirex.gs37.herolauncher;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Per-pack private authenticated save. No export/import; never silently overwrite corrupt saves. */
final class GS37HeroSave {
    private static final String MAGIC = "GS37-HERO-2";
    private static final String LEGACY_MAGIC = "GS37-HERO-1";
    private final String pack;
    private final String alias;
    private final AtomicFile file;
    private final KeyStore keys;

    GS37HeroSave(Context context, String pack) throws Exception {
        if (pack == null || !pack.matches("gs[0-9]{3}")) throw new IllegalArgumentException("invalid pack");
        this.pack = pack;
        alias = "gs37.hero." + pack + ".v1";
        File dir = new File(context.getFilesDir(), "Heroes");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("save directory unavailable");
        file = new AtomicFile(new File(dir, pack + ".dat"));
        keys = KeyStore.getInstance("AndroidKeyStore");
        keys.load(null);
    }
    private SecretKey key(boolean create) throws GeneralSecurityException {
        if (keys.containsAlias(alias)) {
            java.security.Key key = keys.getKey(alias, null);
            if (key instanceof SecretKey) return (SecretKey)key;
            throw new GeneralSecurityException("wrong key type");
        }
        if (!create) throw new GeneralSecurityException("save key missing");
        KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setRandomizedEncryptionRequired(true).build());
        return gen.generateKey();
    }
    GS37HeroProgress loadOrCreate() throws Exception {
        FileInputStream stream;
        try { stream = file.openRead(); }
        catch (FileNotFoundException missing) {
            // An inaccessible existing file must not be treated as a blank save.
            if (file.getBaseFile().exists() || new File(file.getBaseFile()+".bak").exists()) throw missing;
            GS37HeroProgress fresh = new GS37HeroProgress(0);
            save(fresh, true);
            return fresh;
        }
        try (DataInputStream in = new DataInputStream(stream)) {
            String format=in.readUTF();
            boolean legacy=LEGACY_MAGIC.equals(format);
            if(!legacy&&!MAGIC.equals(format))throw new IOException("save format");
            int ivSize = in.readUnsignedByte();
            if (ivSize != 12) throw new IOException("invalid IV");
            byte[] iv = new byte[ivSize];
            in.readFully(iv);
            int length = in.readInt();
            if (length < 16 || length > 256) throw new IOException("save length");
            byte[] ciphertext = new byte[length];
            in.readFully(ciphertext);
            if (in.read() != -1) throw new IOException("trailing data");
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, iv));
            cipher.updateAAD(pack.getBytes(StandardCharsets.UTF_8));
            byte[] plain = cipher.doFinal(ciphertext);
            try (DataInputStream data = new DataInputStream(new ByteArrayInputStream(plain))) {
                if (!pack.equals(data.readUTF())) throw new IOException("wrong pack");
                GS37HeroProgress hero;
                if(legacy)hero=new GS37HeroProgress(data.readLong());
                else hero=new GS37HeroProgress(data.readInt(),data.readLong(),data.readInt());
                if(data.read()!=-1)throw new IOException("invalid hero data");
                return hero;
            }
        }
    }
    void save(GS37HeroProgress hero) throws Exception { save(hero, false); }
    private void save(GS37HeroProgress hero, boolean create) throws Exception {
        ByteArrayOutputStream plain = new ByteArrayOutputStream();
        try (DataOutputStream data = new DataOutputStream(plain)) {
            data.writeUTF(pack);
            data.writeInt(hero.phase());
            data.writeLong(hero.energy());
            data.writeInt(hero.pendingMask());
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(create));
        cipher.updateAAD(pack.getBytes(StandardCharsets.UTF_8));
        byte[] ciphertext = cipher.doFinal(plain.toByteArray()), iv = cipher.getIV();
        if (iv == null || iv.length != 12) throw new GeneralSecurityException("unexpected IV");
        // Serialize before opening the atomic writer; never replace the old file on a failed encryption.
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(encoded)) {
            out.writeUTF(MAGIC); out.writeByte(iv.length); out.write(iv);
            out.writeInt(ciphertext.length); out.write(ciphertext);
        }
        FileOutputStream output = null;
        try {
            output = file.startWrite();
            output.write(encoded.toByteArray());
            file.finishWrite(output);
        } catch (Exception ex) {
            if (output != null) file.failWrite(output);
            throw ex;
        }
    }
}
