package com.dulich.ticketmanagement.entity;

import java.util.regex.Pattern;

public final class TravelPlace {
    private static final Pattern AIRPORT_CODE = Pattern.compile("\\(([A-Z]{3})\\)", Pattern.CASE_INSENSITIVE);

    private TravelPlace() {
    }

    public static boolean same(String first, String second) {
        return first != null && second != null && key(first).equalsIgnoreCase(key(second));
    }

    private static String key(String place) {
        var code = AIRPORT_CODE.matcher(place);
        return code.find() ? code.group(1) : place.trim();
    }
}
