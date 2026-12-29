package com.spotr.plan;

/** How a plan's length is counted (grill Q2). Stored as text ("DAYS" / "MONTHS") in plans and memberships. */
public enum DurationUnit {
    DAYS(365),
    MONTHS(24);

    private final int max;

    DurationUnit(int max) {
        this.max = max;
    }

    /** The longest plan allowed in this unit: 365 days or 24 months. */
    public int max() {
        return max;
    }
}
