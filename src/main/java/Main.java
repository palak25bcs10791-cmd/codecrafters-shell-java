private static List<String> parseInput(String input) {
    List<String> tokens = new ArrayList<>();
    StringBuilder current = new StringBuilder();
    int i = 0;

    while (i < input.length()) {
        char c = input.charAt(i);

        if (c == '\'') {
            // Single quote: everything literal until next '
            i++;
            while (i < input.length() && input.charAt(i) != '\'') {
                current.append(input.charAt(i));
                i++;
            }
            if (i < input.length()) i++; // skip closing '

        } else if (c == '"') {
            // ✅ NEW: Double quote: everything literal until next "
            i++;
            while (i < input.length() && input.charAt(i) != '"') {
                current.append(input.charAt(i));
                i++;
            }
            if (i < input.length()) i++; // skip closing "

        } else if (c == ' ' || c == '\t') {
            // Whitespace outside quotes = argument separator
            if (current.length() > 0) {
                tokens.add(current.toString());
                current = new StringBuilder();
            }
            i++;

        } else {
            current.append(c);
            i++;
        }
    }

    if (current.length() > 0) {
        tokens.add(current.toString());
    }

    return tokens;
}