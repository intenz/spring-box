package dev.springbox.catalog.product;

public final class SlugUtils {

    private SlugUtils() {
    }

    public static String toSlug(String input) {
        String clean = normalizeSlug(input.toLowerCase());
        return clean.isBlank() ? "product" : clean;
    }

    public static String transliterateToSlug(String input) {
        StringBuilder sb = new StringBuilder();
        String lower = input.toLowerCase();
        for (int i = 0; i < lower.length(); i++) {
            char ch = lower.charAt(i);
            sb.append(switch (ch) {
                case 'а' -> "a";
                case 'б' -> "b";
                case 'в' -> "v";
                case 'г' -> "h";
                case 'ґ' -> "g";
                case 'д' -> "d";
                case 'е' -> "e";
                case 'є' -> "ye";
                case 'ж' -> "zh";
                case 'з' -> "z";
                case 'и' -> "y";
                case 'і' -> "i";
                case 'ї' -> "yi";
                case 'й' -> "y";
                case 'к' -> "k";
                case 'л' -> "l";
                case 'м' -> "m";
                case 'н' -> "n";
                case 'о' -> "o";
                case 'п' -> "p";
                case 'р' -> "r";
                case 'с' -> "s";
                case 'т' -> "t";
                case 'у' -> "u";
                case 'ф' -> "f";
                case 'х' -> "kh";
                case 'ц' -> "ts";
                case 'ч' -> "ch";
                case 'ш' -> "sh";
                case 'щ' -> "shch";
                case 'ь', '\'', '’' -> "";
                case 'ю' -> "yu";
                case 'я' -> "ya";
                case 'ы' -> "y";
                case 'э' -> "e";
                case 'ё' -> "yo";
                case 'ъ' -> "";
                default -> String.valueOf(ch);
            });
        }
        return normalizeSlug(sb.toString());
    }

    private static String normalizeSlug(String value) {
        return value.replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    }
}
