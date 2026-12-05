package com.financialcompass.model;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class MealCombo {
    public final String id;
    public final String name;
    public final String mealType;
    public final String category;
    public final double cost;
    public final List<String> items;

    public MealCombo(String id, String name, String mealType, String category,
                     double cost, List<String> items) {
        this.id = id;
        this.name = name;
        this.mealType = mealType;
        this.category = category;
        this.cost = cost;
        this.items = items;
    }

    public static MealCombo fromJson(JSONObject o) throws JSONException {
        List<String> items = new ArrayList<>();
        JSONArray arr = o.optJSONArray("items");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                items.add(arr.optString(i));
            }
        }
        return new MealCombo(
                o.optString("id"),
                o.optString("name"),
                o.optString("mealType"),
                o.optString("category"),
                o.optDouble("cost", 0),
                items);
    }

    public static List<MealCombo> listFromJson(org.json.JSONObject root) throws JSONException {
        List<MealCombo> out = new ArrayList<>();
        org.json.JSONArray arr = root.optJSONArray("combos");
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            out.add(fromJson(arr.getJSONObject(i)));
        }
        return out;
    }
}