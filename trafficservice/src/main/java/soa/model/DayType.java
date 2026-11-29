package soa.model;

/**
 * NORMAL = usual traffic day.
 * PEAK   = a day when customers are more (weekend / festival / sale day),
 *          so stricter limits are applied.
 */
public enum DayType {
    NORMAL,
    PEAK
}
