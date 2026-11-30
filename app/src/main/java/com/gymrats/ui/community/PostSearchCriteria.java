package com.gymrats.ui.community;

import com.google.firebase.firestore.DocumentSnapshot;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class PostSearchCriteria {
    String title = "";
    boolean reportedOnly;
    final Set<String> bodies = new LinkedHashSet<>();
    final Set<String> details = new LinkedHashSet<>();
    final Set<String> equipment = new LinkedHashSet<>();

    PostSearchCriteria copy() {
        PostSearchCriteria result = new PostSearchCriteria();
        result.title = title;
        result.reportedOnly = reportedOnly;
        result.bodies.addAll(bodies);
        result.details.addAll(details);
        result.equipment.addAll(equipment);
        return result;
    }

    boolean isEmpty() {
        return title.trim().isEmpty() && count() == 0 && !reportedOnly;
    }

    int count() {
        return bodies.size() + details.size() + equipment.size();
    }

    boolean matches(DocumentSnapshot post) {
        if (reportedOnly && !"open".equals(post.getString("reportStatus"))) return false;
        String postTitle = post.getString("title");
        if (!title.trim().isEmpty() && (postTitle == null ||
                !postTitle.toLowerCase(Locale.ROOT).contains(title.trim().toLowerCase(Locale.ROOT)))) return false;
        if (!bodies.isEmpty()) {
            boolean matched = bodies.contains(post.getString("primaryBodyPartId"));
            Object secondary = post.get("secondaryBodyPartId");
            if (secondary instanceof List) for (Object id : (List<?>) secondary) matched |= bodies.contains(id);
            if (!matched) return false;
        }
        if (!intersects(details, post.get("detailBodyPartIds"))) return false;
        return intersects(equipment, post.get("equipmentIds"));
    }

    private static boolean intersects(Set<String> chosen, Object stored) {
        if (chosen.isEmpty()) return true;
        if (!(stored instanceof List)) return false;
        for (Object id : (List<?>) stored) if (chosen.contains(id)) return true;
        return false;
    }
}
