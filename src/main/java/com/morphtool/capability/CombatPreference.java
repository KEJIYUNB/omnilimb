package com.morphtool.capability;

public enum CombatPreference {
    SWORD(0, "sword"),
    AXE(1, "axe");

    private final int id;
    private final String serializedName;

    CombatPreference(int id, String serializedName) {
        this.id = id;
        this.serializedName = serializedName;
    }

    public int getId() {
        return id;
    }

    public String getSerializedName() {
        return serializedName;
    }

    public CombatPreference toggle() {
        return this == SWORD ? AXE : SWORD;
    }

    public static CombatPreference byName(String name) {
        return "axe".equals(name) ? AXE : SWORD;
    }
}
