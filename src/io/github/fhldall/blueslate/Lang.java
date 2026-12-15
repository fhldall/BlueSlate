package io.github.fhldall.blueslate;

import java.util.Locale;

final class Lang {
    static volatile boolean en;

    static boolean resolve(String mode, Locale locale) {
        if ("en".equals(mode)) return true;
        if ("zh".equals(mode)) return false;
        String code = locale == null ? "" : locale.getLanguage();
        return !code.equalsIgnoreCase("zh");
    }

    static void apply(String mode) {
        en = resolve(mode, Locale.getDefault());
    }

    static String t(String zh, String english) {
        return en ? english : zh;
    }
}
