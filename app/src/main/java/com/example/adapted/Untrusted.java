// Buddy Android, Apache-2.0. Modified for Omni: expose text boundaries, remove Linux session handling.
package com.example.adapted;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * Text written by others (a web page, a notification, a calendar invite, a command's output) on its way to an agent:
 * kept from passing for Buddy's own words. Buddy marks what comes from the user or from itself with lines such as
 * [BUDDY_USER_UPDATE …]; outside text that carries such a marker has it taken apart, a block of it sits between two
 * lines with a code made for that one prompt, and the user's mid-task messages carry a code only the run was told.
 */
public final class Untrusted {
    private Untrusted() {
    }

    /**
     * In a tool's answer, where a real update of the user's goes (Tools.call puts the chat's mark there). Made anew
     * each time Buddy starts: outside text can't hold it.
     */
    static final String MARK = "\u0001" + code() + "\u0001";

    /** Buddy's markers in outside text, taken apart: they no longer read as Buddy's. */
    public static String defuse(String s) {
        if (s == null || s.indexOf('[') < 0 && s.indexOf('\u0001') < 0) return s;
        return s.replace(MARK, "").replaceAll("(?i)\\[[\\s\\p{Z}\\p{Cf}]*BUDDY_", "[(not Buddy's) BUDDY-");
    }

    /** A field that is one line (a title, a name): line breaks gone, markers taken apart. */
    public static String line(String s) {
        return s == null ? "" : defuse(s.replaceAll("\\s*[\\r\\n\\u2028\\u2029]+\\s*", " ").trim());
    }

    /** Text of several lines under a "- Field:" heading: every further line indented, so none starts a heading of Buddy's. */
    public static String block(String s) {
        return s == null ? "" : defuse(s.replaceAll("\\r\\n?|[\\u2028\\u2029]", "\n").trim()).replace("\n", "\n  ");
    }

    /** A code for one prompt's fence: outside text can't know it, so it can't close the fence. */
    public static String code() {
        byte[] b = new byte[5];
        new SecureRandom().nextBytes(b);
        StringBuilder t = new StringBuilder();
        for (byte x : b) t.append(String.format("%02x", x));
        return t.toString();
    }

    /** content between two lines that carry the code (see code): "<<<code" and "code>>>". */
    public static String fenced(String code, String content) {
        return "<<<" + code + "\n" + (content == null ? "" : content.replace(code, "")) + "\n" + code + ">>>";
    }

}
