package com.taoawa.softwarebackground;

import java.util.Set;

public final class ProcessMatcherTest {
    public static void main(String[] args) {
        check(ProcessMatcher.decodeUid("u0_a123") == 10123, "decode Android app UID");
        check(ProcessMatcher.decodeUid("u10_a7") == 1010007, "decode secondary-user UID");
        check(ProcessMatcher.decodeUid("10042") == 10042, "decode numeric UID");
        check(ProcessMatcher.decodeUid("u0_i123") == -1, "do not guess isolated UID");

        String ps = "UID NAME\n"
                + "u0_a123 com.example.reader\n"
                + "u0_a124 com.example.reader:sync\n"
                + "u0_a125 com.example.readers\n"
                + "10042 org.sample.music\n"
                + "u0_a126 com.taoawa.softwarebackground\n";
        String[] packages = {"com.example.reader", "com.example.readers", "org.sample.music", "com.taoawa.softwarebackground"};
        int[] uids = {10123, 10125, 10042, 10126};
        Set<String> result = ProcessMatcher.runningPackages(ps, packages, uids, "com.taoawa.softwarebackground");
        check(result.contains("com.example.reader"), "match exact app process");
        check(result.contains("com.example.readers"), "match exact neighboring package");
        check(result.contains("org.sample.music"), "match numeric UID");
        check(!result.contains("com.taoawa.softwarebackground"), "exclude this app");
        check(!ProcessMatcher.processBelongsTo("com.example.readers", "com.example.reader"), "avoid package-prefix false match");
        check(ProcessMatcher.processBelongsTo("com.example.reader:worker", "com.example.reader"), "match app service process");
        String fallbackPs = "USER PID PPID NAME\nu0_a123 234 1 com.example.reader\n";
        Set<String> fallback = ProcessMatcher.runningPackages(fallbackPs, packages, uids, "com.taoawa.softwarebackground");
        check(fallback.contains("com.example.reader"), "match app UID in generic ps output");
        System.out.println("ProcessMatcherTest: PASS");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
