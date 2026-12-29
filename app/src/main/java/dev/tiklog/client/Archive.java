package dev.tiklog.client;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Bounded encrypted local archive. No external services. */
final class Archive {
    static final int MAX_EVENTS=2000, MAX_BYTES=8*1024*1024;
    private final AtomicFile file;
    private final SecretKey key;
    private JSONArray events = new JSONArray();
    Archive(Context context) throws Exception {
        file = new AtomicFile(new File(context.getNoBackupFilesDir(), "archive.v1"));
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        String alias = "tiklog_archive_v1";
        if (!ks.containsAlias(alias)) {
            KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
            gen.generateKey();
        }
        key=(SecretKey)ks.getKey(alias,null);
        if (file.getBaseFile().exists()) {
            byte[] raw=file.readFully();
            if(raw.length<29 || raw.length>MAX_BYTES+64 || raw[0]!=1) throw new IllegalStateException("Invalid archive");
            ByteBuffer b=ByteBuffer.wrap(raw); b.get(); byte[] iv=new byte[12]; b.get(iv); byte[] encrypted=new byte[b.remaining()]; b.get(encrypted);
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,iv));
            events=new JSONArray(new String(c.doFinal(encrypted),StandardCharsets.UTF_8));
        }
    }
    synchronized JSONArray snapshot() throws Exception { return new JSONArray(events.toString()); }
    synchronized void clear() { file.delete(); events=new JSONArray(); }
    synchronized int ingest(String account, String conversation, JSONArray items) throws Exception {
        JSONArray next=new JSONArray(events.toString()); int added=0;
        for(int i=0;i<Math.min(items.length(),300);i++) {
            JSONObject item=items.optJSONObject(i); if(item==null) continue;
            String id=item.optString("id"), kind=item.optString("kind"), text=item.optString("text");
            if(id.isEmpty()||id.length()>256||text.length()>16000||!(kind.equals("text")||kind.equals("recalled"))) continue;
            JSONObject previous=null;
            for(int j=next.length()-1;j>=0;j--) {
                JSONObject e=next.getJSONObject(j);
                if(account.equals(e.optString("account"))&&conversation.equals(e.optString("conversation"))&&id.equals(e.optString("id"))) {previous=e;break;}
            }
            if(kind.equals("recalled")) {
                if(previous==null||previous.optString("kind").equals("recalled")) continue;
                text="";
            } else {
                if(text.trim().isEmpty()) continue;
                if(previous!=null && (previous.optString("kind").equals("recalled") || (kind.equals(previous.optString("kind"))&&text.equals(previous.optString("text"))))) continue;
            }
            if(next.length()>=MAX_EVENTS) throw new IllegalStateException("Archive event limit reached");
            JSONObject e=new JSONObject().put("account",account).put("conversation",conversation).put("id",id)
                    .put("kind",kind).put("text",text).put("observedAt",System.currentTimeMillis());
            next.put(e); added++;
        }
        if(added>0) { persist(next); events=next; }
        return added;
    }
    private void persist(JSONArray next) throws Exception {
        byte[] plain=next.toString().getBytes(StandardCharsets.UTF_8);
        if(plain.length>MAX_BYTES) throw new IllegalStateException("Archive size limit reached");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE,key);
        byte[] iv=c.getIV(); if(iv.length!=12) throw new IllegalStateException("Unexpected IV length");
        byte[] ciphertext=c.doFinal(plain);
        byte[] raw=ByteBuffer.allocate(1+iv.length+ciphertext.length).put((byte)1).put(iv).put(ciphertext).array();
        FileOutputStream out=file.startWrite();
        try {out.write(raw); file.finishWrite(out);} catch(Exception e) {file.failWrite(out);throw e;}
    }
}
