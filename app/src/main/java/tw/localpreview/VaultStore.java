package tw.localpreview;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import android.security.keystore.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.util.*;

/** All calls run on AppState.IO. The SQLite file never contains message plaintext. */
final class VaultStore extends SQLiteOpenHelper {
    private static VaultStore instance;
    private static final String KEY_ALIAS = "localpreview.message-key.v1";
    static synchronized VaultStore get(Context c) {
        if (instance == null) instance = new VaultStore(c.getApplicationContext());
        return instance;
    }
    private VaultStore(Context c) { super(c, "vault.db", null, 1); }
    @Override public void onConfigure(SQLiteDatabase db) {
        try (Cursor result=db.rawQuery("PRAGMA secure_delete=ON",null)) { result.moveToFirst(); }
    }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT, token TEXT UNIQUE NOT NULL, nonce BLOB NOT NULL, payload BLOB NOT NULL)");
        db.execSQL("CREATE TABLE seen(seq INTEGER PRIMARY KEY AUTOINCREMENT, token TEXT UNIQUE NOT NULL)");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) { throw new IllegalStateException("Unsupported vault version"); }
    private SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        if (!ks.containsAlias(KEY_ALIAS)) {
            KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setRandomizedEncryptionRequired(true).build());
            return g.generateKey();
        }
        return (SecretKey) ks.getKey(KEY_ALIAS, null);
    }
    static String hash(String input) throws Exception {
        byte[] bytes = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
        StringBuilder out = new StringBuilder(); for (byte b : bytes) out.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
        return out.toString();
    }
    // LINE 長訊先推殘缺版再補全文：同來源／聊天室／發言者、時間差 3 秒內、內文呈前綴關係視為同一則修訂。
    // 短於 24 字不合併，避免連續貼圖／照片（內文相同且極接近）被誤併成一則。
    static final long REVISION_WINDOW_MS=3000;static final int REVISION_MIN_SHORT=24;
    /** @return >0 更新該 id；-2 傳入的是殘缺短版應丟棄；0 一般新增。 */
    private long findRevision(SQLiteDatabase db,Message m) {
        try (Cursor c=db.rawQuery("SELECT id,token,nonce,payload FROM messages ORDER BY id DESC LIMIT 20",null)) {
            while (c.moveToNext()) {
                Message old;try{old=decode(c);}catch(Exception ignored){continue;}
                if(!old.source.equals(m.source)||!old.title.equals(m.title)||!old.sender.equals(m.sender))continue;
                if(Math.abs(old.time-m.time)>REVISION_WINDOW_MS)continue;
                if(m.body.length()>old.body.length() && m.body.startsWith(old.body) && old.body.length()>=REVISION_MIN_SHORT)return c.getLong(0);
                if(old.body.length()>m.body.length() && old.body.startsWith(m.body) && m.body.length()>=REVISION_MIN_SHORT)return -2;
            }
        }catch(Exception ignored){}
        return 0;
    }
    long add(Message m, String token, List<Long> evicted) throws Exception {
        SQLiteDatabase db = getWritableDatabase(); String digest = hash(token);
        try (Cursor cursor = db.rawQuery("SELECT 1 FROM seen WHERE token=?", new String[]{digest})) { if (cursor.moveToFirst()) return -1; }
        long revision=findRevision(db,m);
        if(revision==-2){ContentValues s=new ContentValues();s.put("token",digest);db.insertOrThrow("seen",null,s);return -1;}
        // 修訂更新且新版內文沒附圖時沿用舊圖，必須在加密前完成（payload 由 m.json() 產生）。
        if(revision>0 && m.image.isEmpty()){try{Message prev=find(revision);if(prev!=null)m.image=prev.image;}catch(Exception ignored){}}
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE, key());
        cipher.updateAAD(digest.getBytes(StandardCharsets.UTF_8));
        byte[] data = cipher.doFinal(m.json().getBytes(StandardCharsets.UTF_8));
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues(); v.put("token", digest); v.put("nonce", cipher.getIV()); v.put("payload", data);
            long id;
            if(revision>0){db.update("messages",v,"id=?",new String[]{Long.toString(revision)});id=revision;}
            else id=db.insertOrThrow("messages", null, v);
            ContentValues s = new ContentValues(); s.put("token", digest); db.insertOrThrow("seen", null, s);
            try (Cursor old = db.rawQuery("SELECT id FROM messages ORDER BY id DESC LIMIT -1 OFFSET 300", null)) { while (old.moveToNext()) evicted.add(old.getLong(0)); }
            db.execSQL("DELETE FROM messages WHERE id IN (SELECT id FROM messages ORDER BY id DESC LIMIT -1 OFFSET 300)");
            db.execSQL("DELETE FROM seen WHERE seq IN (SELECT seq FROM seen ORDER BY seq DESC LIMIT -1 OFFSET 4096)");
            db.setTransactionSuccessful(); m.id = id; return id;
        } finally { db.endTransaction(); }
    }
    private Message decode(Cursor cursor) throws Exception {
        String token = cursor.getString(1);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, cursor.getBlob(2)));
        cipher.updateAAD(token.getBytes(StandardCharsets.UTF_8));
        return Message.parse(cursor.getLong(0), new String(cipher.doFinal(cursor.getBlob(3)), StandardCharsets.UTF_8));
    }
    List<Message> recent() throws Exception {
        List<Message> all = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,token,nonce,payload FROM messages ORDER BY id DESC", null)) {
            while (c.moveToNext()) all.add(decode(c));
        }
        all.sort((a,b) -> a.time == b.time ? Long.compare(b.id,a.id) : Long.compare(b.time,a.time));
        return all;
    }
    Message find(long id) throws Exception {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,token,nonce,payload FROM messages WHERE id=?", new String[]{Long.toString(id)})) { return c.moveToFirst() ? decode(c) : null; }
    }
    void remove(Collection<Long> ids) {
        SQLiteDatabase db = getWritableDatabase(); db.beginTransaction();
        try { for (long id : ids) db.delete("messages", "id=?", new String[]{Long.toString(id)}); db.setTransactionSuccessful(); }
        finally { db.endTransaction(); }
    }
    void clear() { getWritableDatabase().delete("messages", null, null); }
}
