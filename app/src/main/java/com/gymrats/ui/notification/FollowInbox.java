package com.gymrats.ui.notification;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Merge the canonical inbox and current follower documents without writing to followers. */
final class FollowInbox {
    static final class Row {
        final DocumentSnapshot document;
        final boolean fallback;
        final Timestamp time;
        final String type, actor, key;

        Row(DocumentSnapshot doc, boolean fallback) {
            document = doc;
            this.fallback = fallback;
            time = doc.getTimestamp("createdAt");
            type = fallback ? "follow" : doc.getString("type");
            actor = fallback ? doc.getId() : doc.getString("actorId");
            // The serverTimestamp on the relationship and the trigger createTime
            // identify the same commit. Re-following gives the actor a new key.
            key = "follow".equals(type) && actor != null && time != null
                    ? actor + ":" + time.getSeconds() + ":" + time.getNanoseconds() : null;
        }
    }

    static List<Row> merge(String owner, List<DocumentSnapshot> alerts,
                           List<DocumentSnapshot> followers) {
        ArrayList<Row> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (DocumentSnapshot doc : alerts) {
            Row row = new Row(doc, false);
            if (row.key == null || seen.add(row.key)) result.add(row);
        }
        for (DocumentSnapshot doc : followers) {
            Row row = new Row(doc, true);
            if (row.key != null && !owner.equals(row.actor) && seen.add(row.key)) result.add(row);
        }
        result.sort((a, b) -> {
            if (a.time == null) return b.time == null ? 0 : 1;
            if (b.time == null) return -1;
            return b.time.compareTo(a.time);
        });
        return result;
    }
}
