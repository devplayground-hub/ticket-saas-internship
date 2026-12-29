package com.example.jira.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

// Checks every uploaded file before it is saved: name, type, size limit and real content
@Component
public class AttachmentValidator {

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    public static final int MAX_PER_ISSUE = 5;

    private static final int MAX_NAME_LENGTH = 100;
    // Stops "decompression bombs": a small PNG that opens as a gigantic picture
    private static final long MAX_IMAGE_PIXELS = 40_000_000L;

    // Allowed extension -> the content type that we store and send back
    private static final Map<String, String> ALLOWED = Map.of(
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "pdf", "application/pdf",
            "txt", "text/plain",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document");

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PDF = {'%', 'P', 'D', 'F', '-'};

    private ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    // Removes folders, strange characters and control characters from the file name
    public String cleanName(String original) {
        if (original == null || original.isBlank()) {
            throw bad("File name is missing");
        }
        String name = original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("\\p{Cntrl}", "").trim();
        name = name.replaceAll("[^\\p{L}\\p{N} ._()\\-]", "_");

        int dot = name.lastIndexOf('.');
        if (name.isEmpty() || dot < 1 || dot == name.length() - 1) {
            throw bad("File must have a name and an extension, for example photo.png");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw bad("File name can be at most " + MAX_NAME_LENGTH + " characters");
        }
        return name;
    }

    // Only the LAST extension counts, so report.pdf.exe is seen as .exe and rejected
    public String extensionOf(String cleanName) {
        String ext = cleanName.substring(cleanName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED.containsKey(ext)) {
            throw bad("This file type is not allowed. Allowed: JPG, PNG, PDF, TXT, DOCX");
        }
        return ext;
    }

    public String contentTypeFor(String ext) {
        return ALLOWED.get(ext);
    }

    // The bytes inside the file must really belong to the type that the name claims
    public void checkContent(String ext, byte[] data) {
        boolean ok = switch (ext) {
            case "png" -> startsWith(data, PNG);
            case "jpg", "jpeg" -> startsWith(data, JPEG);
            case "pdf" -> containsWithin(data, PDF, 1024);
            case "docx" -> isDocx(data);
            case "txt" -> looksLikeText(data);
            default -> false;
        };
        if (!ok) {
            throw bad("File content does not match its type");
        }
        if (ext.equals("png") || ext.equals("jpg") || ext.equals("jpeg")) {
            checkImage(data);
        }
    }

    private boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private boolean containsWithin(byte[] data, byte[] pattern, int limit) {
        int end = Math.min(data.length, limit) - pattern.length;
        for (int i = 0; i <= end; i++) {
            boolean match = true;
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) {
                    match = false;
                    break;
                }
            }
            if (match) {
                return true;
            }
        }
        return false;
    }

    // A .docx is a zip file. We only read the name of the first entry, we never unzip it
    private boolean isDocx(byte[] data) {
        if (data.length < 30 || data[0] != 0x50 || data[1] != 0x4B || data[2] != 0x03 || data[3] != 0x04) {
            return false;
        }
        int nameLength = (data[26] & 0xFF) | ((data[27] & 0xFF) << 8);
        if (nameLength == 0 || 30 + nameLength > data.length) {
            return false;
        }
        String first = new String(data, 30, nameLength, StandardCharsets.UTF_8);
        return first.equals("[Content_Types].xml")
                || first.startsWith("_rels/")
                || first.startsWith("word/")
                || first.startsWith("docProps/");
    }

    // Plain text has no zero bytes and no control characters (except tab and line breaks)
    private boolean looksLikeText(byte[] data) {
        for (byte b : data) {
            int v = b & 0xFF;
            if (v == 0) {
                return false;
            }
            if (v < 0x20 && v != '\t' && v != '\n' && v != '\r' && v != 0x0C) {
                return false;
            }
        }
        return true;
    }

    // Reads only the width and height, never the whole picture
    private void checkImage(byte[] data) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            if (in == null) {
                throw bad("This file is not a valid image");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw bad("This file is not a valid image");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels <= 0 || pixels > MAX_IMAGE_PIXELS) {
                    throw bad("Image dimensions are too large");
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ResponseStatusException) {
                throw (ResponseStatusException) e;
            }
            throw bad("This file is not a valid image");
        }
    }
}