package tw.localpreview;

import org.json.*;

final class Message {
    long id, time;
    String source = "", title = "", sender = "", body = "", avatar = "", kind = "", image = "";
    String json() throws JSONException {
        return new JSONObject().put("source", source).put("title", title).put("sender", sender)
            .put("body", body).put("time", time).put("avatar", avatar).put("kind",kind).put("image",image).toString();
    }
    static Message parse(long id, String value) throws JSONException {
        JSONObject j = new JSONObject(value);
        Message m = new Message(); m.id = id; m.time = j.getLong("time");
        m.source = j.getString("source"); m.title = j.getString("title");
        m.sender = j.optString("sender"); m.body = j.getString("body"); m.avatar = j.optString("avatar");
        m.kind = j.optString("kind"); m.image = j.optString("image");
        return m;
    }
    String displayBody() { return sender.isEmpty() || sender.equals(title) ? body : sender + "：" + body; }
}
