package tw.localpreview;

import android.app.*;
import android.os.*;
import android.service.notification.*;
import org.json.JSONArray;
import java.util.*;

final class NotificationParser {
    static final class Entry {
        Message message; String token; android.graphics.drawable.Icon icon;
        Entry(Message m, String t, android.graphics.drawable.Icon i) { message=m; token=t; icon=i; }
    }
    static String text(CharSequence s) { return s == null ? "" : s.toString().trim(); }
    static List<Entry> parse(StatusBarNotification sbn) {
        List<Entry> result = new ArrayList<>();
        String source = AppState.source(sbn.getPackageName()); if (source == null) return result;
        Notification n = sbn.getNotification();
        if (n == null || sbn.isOngoing() || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0
            || Notification.CATEGORY_CALL.equals(n.category) || n.fullScreenIntent != null || n.extras == null) return result;
        String title=text(n.extras.getCharSequence(Notification.EXTRA_TITLE));
        String room=text(n.extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));
        Parcelable[] batch=n.extras.getParcelableArray(Notification.EXTRA_MESSAGES);
        Map<String,Integer> repeats=new HashMap<>();
        if (batch != null) for (Parcelable raw : batch) {
            if (!(raw instanceof Bundle)) continue;
            Bundle b=(Bundle)raw; String body=text(b.getCharSequence("text")); if(body.isEmpty()) continue;
            Person person=b.getParcelable("sender_person");
            String sender=text(person == null ? b.getCharSequence("sender") : person.getName());
            long stamp=b.getLong("time",0);
            Message m=new Message(); m.source=source; m.title=room.isEmpty()?title:room;
            m.sender=sender; m.body=body; m.time=stamp>0?stamp:sbn.getPostTime();
            if("LINE".equals(source)) {
                if(m.title.contains("未接來電"))m.kind="未接來電";
                else if(n.extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION,false) || !room.isEmpty() && !sender.isEmpty() && !sender.equals(room))m.kind="群組（通知判斷）";
                else if(person!=null && person.getIcon()!=null)m.kind="好友／官方帳號（推測）";
                else if(n.getLargeIcon()!=null)m.kind="社群（推測）";
            }
            String key=new JSONArray().put(sbn.getPackageName()).put(sbn.getKey()).put(m.title).put(sender).put(body).put(stamp).toString();
            int occurrence=repeats.containsKey(key)?repeats.get(key)+1:1; repeats.put(key,occurrence);
            result.add(new Entry(m,key+":"+occurrence,person!=null && person.getIcon()!=null?person.getIcon():n.getLargeIcon()));
        }
        if (result.isEmpty()) {
            String body=text(n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
            if(body.isEmpty()) body=text(n.extras.getCharSequence(Notification.EXTRA_TEXT));
            if(!body.isEmpty()) {
                Message m=new Message(); m.source=source; m.title=title; m.body=body; m.time=sbn.getPostTime();
                if("LINE".equals(source) && title.contains("未接來電"))m.kind="未接來電";
                String key=new JSONArray().put(sbn.getPackageName()).put(sbn.getKey()).put(m.time).put(title).put(body).toString();
                result.add(new Entry(m,key,n.getLargeIcon()));
            }
        }
        return result;
    }
}
