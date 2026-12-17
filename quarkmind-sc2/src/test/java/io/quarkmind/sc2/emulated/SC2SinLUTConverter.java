package io.quarkmind.sc2.emulated;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.TreeMap;

/**
 * Converts SC2 Bank XML (from Galaxy script) to sc2-sin-lut.csv resource file.
 *
 * <p>Usage: run with bank file path as argument.
 * <pre>
 * java SC2SinLUTConverter ~/Library/Application\ Support/Blizzard/StarCraft\ II/Banks/1-S2-1-1/SC2SinLUT.SC2Bank
 * </pre>
 * Output: quarkmind-sc2/src/test/resources/sc2-sin-lut.csv
 */
public class SC2SinLUTConverter {
    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("Usage: SC2SinLUTConverter <path-to-SC2SinLUT.SC2Bank>");
            System.exit(1);
        }

        var doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new File(args[0]));
        var keys = doc.getElementsByTagName("Key");
        TreeMap<Integer, String> chunks = new TreeMap<>();

        for (int i = 0; i < keys.getLength(); i++) {
            var key = keys.item(i);
            String name = key.getAttributes().getNamedItem("name").getTextContent();
            if (!name.startsWith("chunk_")) continue;
            int idx = Integer.parseInt(name.substring(6));
            var valueNodes = ((org.w3c.dom.Element) key).getElementsByTagName("Value");
            if (valueNodes.getLength() > 0) {
                String data = valueNodes.item(0).getAttributes().getNamedItem("string").getTextContent();
                chunks.put(idx, data);
            }
        }

        String outPath = "quarkmind-sc2/src/test/resources/sc2-sin-lut.csv";
        try (PrintWriter out = new PrintWriter(new FileWriter(outPath))) {
            int count = 0;
            for (var entry : chunks.entrySet()) {
                String[] vals = entry.getValue().split(",");
                for (String val : vals) {
                    out.println(val.trim());
                    count++;
                }
            }
            System.out.printf("Wrote %d entries to %s%n", count, outPath);
        }
    }
}
