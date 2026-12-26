package gpsplus.rtkgps.utils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

/** Reads and writes preferences in the format of the shared_prefs files of Android */
public final class PreferencesXml {

    private static final String PASSWORD_SUFFIX = "_password";

    /** The settings that tell to whom a password belongs */
    private static final String[] ACCOUNT_SUFFIXES = {"_host", "_port", "_user"};

    private PreferencesXml() {}

    public static byte[] write(Map<String, ?> values) throws IOException {
        try {
            final Document doc =
                    DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
            final Element map = doc.createElement("map");
            doc.appendChild(map);
            for (Map.Entry<String, ?> entry : values.entrySet()) {
                final Object value = entry.getValue();
                if (value == null) continue;
                final Element e = doc.createElement(getTag(value));
                e.setAttribute("name", entry.getKey());
                if (value instanceof String) {
                    e.setTextContent((String) value);
                } else if (value instanceof Set) {
                    for (Object item : (Set<?>) value) {
                        final Element child = doc.createElement("string");
                        child.setTextContent((String) item);
                        e.appendChild(child);
                    }
                } else {
                    e.setAttribute("value", value.toString());
                }
                map.appendChild(e);
            }
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            TransformerFactory.newInstance()
                    .newTransformer()
                    .transform(new DOMSource(doc), new StreamResult(out));
            return out.toByteArray();
        } catch (ParserConfigurationException | TransformerException e) {
            throw new IOException(e);
        }
    }

    /** @throws IOException if the file is not a complete preferences file */
    public static Map<String, Object> read(byte[] xml) throws IOException {
        final Document doc;
        try {
            doc =
                    DocumentBuilderFactory.newInstance()
                            .newDocumentBuilder()
                            .parse(new ByteArrayInputStream(xml));
        } catch (ParserConfigurationException | SAXException e) {
            throw new IOException(e);
        }
        final Element map = doc.getDocumentElement();
        if (doc.getDoctype() != null || !"map".equals(map.getTagName())) {
            throw new IOException("Not a preferences file");
        }

        final Map<String, Object> values = new LinkedHashMap<>();
        for (Node n = map.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (!(n instanceof Element)) continue;
            final Element e = (Element) n;
            if ("null".equals(e.getTagName())) continue;
            if (!e.hasAttribute("name")) throw new IOException("Preference without a name");
            values.put(e.getAttribute("name"), readValue(e));
        }
        return values;
    }

    /** Removes the passwords, for files that others can read */
    public static Map<String, Object> withoutPasswords(Map<String, ?> values) {
        final Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            if (!entry.getKey().endsWith(PASSWORD_SUFFIX)) {
                result.put(entry.getKey(), entry.getValue());
            }
        }
        return result;
    }

    /**
     * Adds the current passwords that are missing in the loaded values, but only for
     * the same server and user: a password must not be sent to another server.
     */
    public static void keepPasswords(Map<String, Object> loaded, Map<String, ?> current) {
        for (Map.Entry<String, ?> entry : current.entrySet()) {
            final String key = entry.getKey();
            if (!key.endsWith(PASSWORD_SUFFIX) || loaded.containsKey(key)) continue;
            final String prefix = key.substring(0, key.length() - PASSWORD_SUFFIX.length());
            boolean sameAccount = true;
            for (String suffix : ACCOUNT_SUFFIXES) {
                final Object now = current.get(prefix + suffix);
                final Object then = loaded.get(prefix + suffix);
                sameAccount &= now == null ? then == null : now.equals(then);
            }
            if (sameAccount) loaded.put(key, entry.getValue());
        }
    }

    private static String getTag(Object value) throws IOException {
        if (value instanceof String) return "string";
        if (value instanceof Set) return "set";
        if (value instanceof Boolean) return "boolean";
        if (value instanceof Integer) return "int";
        if (value instanceof Long) return "long";
        if (value instanceof Float) return "float";
        throw new IOException("Unexpected type " + value.getClass());
    }

    private static Object readValue(Element e) throws IOException {
        final String value = e.getAttribute("value");
        try {
            switch (e.getTagName()) {
                case "string":
                    return e.getTextContent();
                case "boolean":
                    return Boolean.valueOf(value);
                case "int":
                    return Integer.valueOf(value);
                case "long":
                    return Long.valueOf(value);
                case "float":
                    return Float.valueOf(value);
                case "set":
                    final Set<String> items = new LinkedHashSet<>();
                    for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
                        if (n instanceof Element) items.add(n.getTextContent());
                    }
                    return items;
                default:
                    throw new IOException("Unexpected element " + e.getTagName());
            }
        } catch (NumberFormatException ex) {
            throw new IOException(ex);
        }
    }
}
