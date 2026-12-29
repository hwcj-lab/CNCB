package com.example.bioplatform.research.common;

import java.util.Locale;

/** 仅统一大小写及Unicode空白；不按子串、简称或相似拼写合并不同人员和机构。 */
public final class MemberText {
    private MemberText() {}
    public static String display(String value) {
        return value == null ? "" : value.replaceAll("[\\p{Z}\\s]+", " ").trim();
    }
    public static String keyText(String value) { return display(value).toLowerCase(Locale.ROOT); }
    public static String identity(String type, String name, String author, String institution) {
        if (!"AUTHOR".equals(type)) return keyText(name);
        String a=keyText(author), i=keyText(institution);
        if (a.isEmpty()) return keyText(name);
        return i.isEmpty() ? a : a+"\u001f"+i;
    }
}
