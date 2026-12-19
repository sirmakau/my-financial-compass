package com.financialcompass.model;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One row from GET /api/v1/categories. */
public final class Category {

    public final String id;
    public final String name;
    public final String kind;

    private Category(JSONObject row) {
        id = row.optString("id", "");
        name = row.optString("name", "");
        kind = row.optString("kind", "expense");
    }

    public static List<Category> listFromJson(JSONObject wrapper) {
        JSONArray rows = wrapper.optJSONArray("categories");
        List<Category> parsed = new ArrayList<>();
        if (rows != null) {
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row != null) {
                    parsed.add(new Category(row));
                }
            }
        }
        return Collections.unmodifiableList(parsed);
    }
}
