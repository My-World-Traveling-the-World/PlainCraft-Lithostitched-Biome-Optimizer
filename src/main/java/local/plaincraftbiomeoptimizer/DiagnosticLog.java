package local.plaincraftbiomeoptimizer;

import java.util.Locale;

public final class DiagnosticLog {
    private DiagnosticLog() {
    }

    public static void infof(String format, Object... arguments) {
        System.out.println(format(format, arguments));
    }

    public static void errorf(String format, Object... arguments) {
        System.err.println(format(format, arguments));
    }

    private static String format(String format, Object... arguments) {
        String message = String.format(Locale.ROOT, format, arguments);
        int end = message.length();
        while (end > 0) {
            char character = message.charAt(end - 1);
            if (character != '\r' && character != '\n') {
                break;
            }
            end--;
        }
        return message.substring(0, end);
    }
}
