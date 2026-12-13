package com.kettik.service;

/** Номера телефонов приводим к одному виду: «+» и цифры. Так «+996 555 12-34-56» и «996555123456» — один номер. */
public final class PhoneNumbers {

    private PhoneNumbers() {
    }

    public static String normalize(String raw) {
        if (raw == null) return null;
        String digits = raw.replaceAll("\\D", "");
        return digits.isEmpty() ? null : "+" + digits;
    }

    public static boolean same(String a, String b) {
        String na = normalize(a);
        return na != null && na.equals(normalize(b));
    }
}
