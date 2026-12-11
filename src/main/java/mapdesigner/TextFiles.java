package mapdesigner;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;


final class TextFiles {

    private TextFiles() {
    }

    // look up a resource by its packaged name. report a missing file before trying to read from it.
    static ArrayList<String> readLines(String resource) throws IOException {
        InputStream stream = TextFiles.class.getResourceAsStream(resource);
        if (stream == null) {
            throw new IOException("File not found: " + resource);
        }

        ArrayList<String> lines = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            // read and keep each line until the reader reaches the end of the file.
            while (line != null) {
                lines.add(line);
                line = reader.readLine();
            }
        }
        return lines;
    }
}
