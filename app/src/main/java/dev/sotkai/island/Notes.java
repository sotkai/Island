package dev.sotkai.island;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class Notes {
    static final class Item {
        final int id;
        final String body;
        final long reminder;

        Item(int id, String body, long reminder) {
            this.id = id;
            this.body = body;
            this.reminder = reminder;
        }
    }

    private final Prefs p;

    Notes(Prefs prefs) { p = prefs; }

    List<Item> all() {
        List<Item> values = new ArrayList<>();
        String raw = p.value(Prefs.NOTES);
        if (raw.isEmpty()) return values;
        try {
            JSONArray json = new JSONArray(raw);
            for (int i = 0; i < json.length(); i++) {
                JSONObject obj = json.optJSONObject(i);
                if (obj != null && obj.has("body")) {
                    values.add(new Item(obj.getInt("id"), obj.getString("body"), obj.optLong("when")));
                }
            }
        } catch (JSONException ignored) {
            // Keep entries decoded before a corrupt record.
        }
        return values;
    }

    void save(int id, String body, long reminder) {
        List<Item> values = all();
        values.removeIf(item -> item.id == id);
        int nextId = id == 0 ? p.number("noteId", 100) : id;
        if (id == 0) p.set("noteId", nextId + 1);
        Item item = new Item(nextId, body.trim(), reminder);
        values.add(0, item);
        persist(values);
        AlarmReceiver.scheduleNote(p.app, item);
    }

    void delete(int id) {
        List<Item> values = all();
        values.removeIf(item -> item.id == id);
        persist(values);
        AlarmReceiver.scheduleNote(p.app, new Item(id, "", 0));
        Alerts.dismiss(p.app, id);
    }

    void reschedule(boolean all) {
        long time = System.currentTimeMillis();
        List<Item> values = all();
        boolean changed = false;
        for (int i = 0; i < values.size(); i++) {
            Item item = values.get(i);
            if (item.reminder <= 0) continue;
            if (item.reminder <= time) {
                values.set(i, new Item(item.id, item.body, 0));
                changed = true;
                Alerts.remind(p, item.id, "Напоминание", item.body, Panel.NOTES);
            } else if (all) AlarmReceiver.scheduleNote(p.app, item);
        }
        if (changed) persist(values);
    }

    private void persist(List<Item> items) {
        JSONArray json = new JSONArray();
        try {
            for (Item item : items) json.put(new JSONObject()
                    .put("id", item.id).put("body", item.body).put("when", item.reminder));
        } catch (JSONException problem) {
            throw new IllegalStateException(problem);
        }
        p.set(Prefs.NOTES, json.toString());
    }
}
