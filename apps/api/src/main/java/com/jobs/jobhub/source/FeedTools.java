package com.jobs.jobhub.source;

import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

final class FeedTools {
    private FeedTools() {}

    record Item(Element xml) {
        String get(String tag) {
            var values = all(tag);
            return values.isEmpty() ? "" : values.get(0);
        }

        List<String> all(String tag) {
            var nodes = xml.getElementsByTagName(tag);
            var values = new ArrayList<String>();
            for (int i = 0; i < nodes.getLength(); i++) values.add(plainText(nodes.item(i).getTextContent()));
            return values;
        }

        Instant published() {
            try {
                return OffsetDateTime.parse(get("pubDate"), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
            } catch (DateTimeParseException missing) {
                return null;
            }
        }
    }

    static List<Item> readRss(RestClient client, String url) {
        byte[] body = client.get().uri(url).retrieve().body(byte[].class);
        if (body == null) throw new IllegalStateException("Empty feed");
        try {
            var factory = DocumentBuilderFactory.newInstance();
            // The feed comes from another website, so never resolve entities or external files.
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            var nodes = factory.newDocumentBuilder().parse(new ByteArrayInputStream(body)).getElementsByTagName("item");
            var items = new ArrayList<Item>();
            for (int i = 0; i < nodes.getLength(); i++) items.add(new Item((Element) nodes.item(i)));
            return items;
        } catch (Exception ex) {
            throw new IllegalStateException("Unreadable feed", ex);
        }
    }

    static String plainText(String html) {
        if (html == null) return "";
        return HtmlUtils.htmlUnescape(html.replaceAll("<[^>]*>", " ")).replaceAll("\\s+", " ").strip();
    }

    static List<String> clean(Stream<String> values) {
        return values.map(FeedTools::plainText).filter(value -> !value.isBlank()).distinct().toList();
    }

    // Some feeds have no numeric IDs. 48 bits of the hash stay exact as a JavaScript number.
    static long idFor(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return (ByteBuffer.wrap(hash).getLong() >>> 16) | 1;
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    static boolean safeLink(String value, String host, String path) {
        return safeLink(value) && host.equalsIgnoreCase(URI.create(value).getHost())
                && URI.create(value).normalize().getPath().startsWith(path);
    }

    static boolean safeLink(String value) {
        if (value == null) return false;
        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getUserInfo() == null && uri.getPort() == -1;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }
}
