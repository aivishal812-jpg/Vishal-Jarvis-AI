package com.myraa.mobile;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Base64;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Zero-permission Storage Access Framework (SAF) file attachment staging for Jarvis chat.
 * Supports text/code/JSON/CSV/Markdown/HTML files (readable by both Gemini and GitHub Models)
 * and PDFs (native inline_data for Gemini + readable metadata/text fallback for OpenAI-compatible models).
 */
final class FileAttachment {
  static final class Payload {
    final String name;
    final String mime;
    final long sizeBytes;
    final String textContent;
    final String base64Pdf;

    Payload(String name, String mime, long sizeBytes, String textContent, String base64Pdf) {
      this.name = name;
      this.mime = mime;
      this.sizeBytes = sizeBytes;
      this.textContent = textContent;
      this.base64Pdf = base64Pdf;
    }

    boolean isPdf() {
      return "application/pdf".equalsIgnoreCase(mime) || name.toLowerCase(Locale.ROOT).endsWith(".pdf");
    }

    JSONObject toSummaryJson() {
      JSONObject obj = new JSONObject();
      try {
        obj.put("name", name);
        obj.put("mime", mime);
        obj.put("sizeBytes", sizeBytes);
        obj.put("sizeLabel", formatSize(sizeBytes));
        obj.put("isPdf", isPdf());
      } catch (Exception ignored) { }
      return obj;
    }

    String buildPromptPrefix() {
      StringBuilder sb = new StringBuilder();
      sb.append("[Attached File: ").append(name).append(" (").append(mime).append(", ").append(formatSize(sizeBytes)).append(")]\n");
      if (textContent != null && !textContent.isEmpty()) {
        sb.append("```file\n").append(textContent).append("\n```\n\n");
      } else if (isPdf()) {
        sb.append("(PDF document attached natively for inspection.)\n\n");
      }
      return sb.toString();
    }
  }

  private static final int MAX_TEXT_BYTES = 48 * 1024;
  private static final int MAX_PDF_BYTES = 4 * 1024 * 1024;
  private static volatile Payload staged;
  private static final Map<String, Payload> BY_TASK = new ConcurrentHashMap<>();

  static JSONObject stage(Context context, Uri uri) throws Exception {
    if (context == null || uri == null) throw new IllegalArgumentException("No file selected.");
    ContentResolver cr = context.getContentResolver();
    String mime = cr.getType(uri);
    String name = queryDisplayName(cr, uri);
    long declaredSize = querySize(cr, uri);
    if (name.isEmpty()) name = "attached-file";
    String lowerName = name.toLowerCase(Locale.ROOT);
    if (mime == null || mime.trim().isEmpty()) {
      mime = inferMime(lowerName);
    }

    boolean isPdf = "application/pdf".equalsIgnoreCase(mime) || lowerName.endsWith(".pdf");
    if (isPdf) {
      byte[] bytes = readBytesLimited(cr, uri, MAX_PDF_BYTES);
      if (bytes.length == 0) throw new IllegalArgumentException("That PDF file is empty.");
      String b64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
      String extracted = extractReadableAsciiFromPdf(bytes, 12000);
      staged = new Payload(name, "application/pdf", Math.max(declaredSize, bytes.length), extracted, b64);
      return staged.toSummaryJson();
    }

    if (!isLikelyTextFile(mime, lowerName)) {
      throw new IllegalArgumentException("Unsupported file type (" + name + "). Attach an image, PDF, text, CSV, JSON, Markdown, or code file.");
    }
    byte[] bytes = readBytesLimited(cr, uri, MAX_TEXT_BYTES + 1);
    boolean truncated = bytes.length > MAX_TEXT_BYTES;
    int len = Math.min(bytes.length, MAX_TEXT_BYTES);
    String text = new String(bytes, 0, len, StandardCharsets.UTF_8);
    if (truncated) text += "\n... (file trimmed at 48 KB for fast AI analysis)";
    if (text.trim().isEmpty()) throw new IllegalArgumentException("That file appears empty.");
    staged = new Payload(name, mime, Math.max(declaredSize, bytes.length), text, null);
    return staged.toSummaryJson();
  }

  static boolean hasStaged() { return staged != null; }

  static JSONObject stagedSummary() {
    Payload p = staged;
    return p == null ? null : p.toSummaryJson();
  }

  static void clear() { staged = null; }

  static boolean claim(String taskId) {
    Payload p = staged;
    staged = null;
    if (p == null || taskId == null) return false;
    BY_TASK.put(taskId, p);
    return true;
  }

  static Payload take(String taskId) {
    return taskId == null ? null : BY_TASK.remove(taskId);
  }

  static boolean isLikelyTextFile(String mime, String lowerName) {
    String m = mime == null ? "" : mime.toLowerCase(Locale.ROOT);
    if (m.startsWith("text/") || m.contains("json") || m.contains("xml") || m.contains("javascript")
        || m.contains("typescript") || m.contains("csv") || m.contains("yaml") || m.contains("x-sh")
        || m.contains("sql") || m.contains("markdown")) {
      return true;
    }
    String[] exts = {
      ".txt", ".md", ".csv", ".tsv", ".json", ".xml", ".html", ".htm", ".css", ".js", ".ts",
      ".jsx", ".tsx", ".java", ".kt", ".kts", ".py", ".c", ".cpp", ".h", ".hpp", ".cs", ".go",
      ".rs", ".rb", ".php", ".sql", ".sh", ".yaml", ".yml", ".toml", ".ini", ".cfg", ".log", ".gradle"
    };
    for (String ext : exts) {
      if (lowerName.endsWith(ext)) return true;
    }
    return false;
  }

  private static String inferMime(String lowerName) {
    if (lowerName.endsWith(".pdf")) return "application/pdf";
    if (lowerName.endsWith(".json")) return "application/json";
    if (lowerName.endsWith(".csv")) return "text/csv";
    if (lowerName.endsWith(".html") || lowerName.endsWith(".htm")) return "text/html";
    if (lowerName.endsWith(".md")) return "text/markdown";
    return "text/plain";
  }

  private static byte[] readBytesLimited(ContentResolver cr, Uri uri, int maxBytes) throws Exception {
    try (InputStream in = cr.openInputStream(uri); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      if (in == null) throw new IllegalArgumentException("Could not open that file.");
      byte[] buf = new byte[8192];
      int n;
      int total = 0;
      while ((n = in.read(buf)) != -1) {
        int allow = Math.min(n, maxBytes - total);
        if (allow > 0) {
          out.write(buf, 0, allow);
          total += allow;
        }
        if (total >= maxBytes) break;
      }
      return out.toByteArray();
    }
  }

  /** Lightweight fallback extractor for uncompressed PDF text runs when using non-PDF-native models. */
  static String extractReadableAsciiFromPdf(byte[] pdfBytes, int maxChars) {
    if (pdfBytes == null || pdfBytes.length == 0) return "";
    StringBuilder out = new StringBuilder();
    StringBuilder run = new StringBuilder();
    for (int i = 0; i < pdfBytes.length && out.length() < maxChars; i++) {
      int b = pdfBytes[i] & 0xFF;
      if ((b >= 32 && b <= 126) || b == '\t') {
        run.append((char) b);
      } else {
        flushPdfRun(run, out, maxChars);
      }
    }
    flushPdfRun(run, out, maxChars);
    String res = out.toString().trim();
    return res.length() >= 24 ? res : "";
  }

  private static void flushPdfRun(StringBuilder run, StringBuilder out, int maxChars) {
    if (run.length() >= 8) {
      String s = run.toString().replaceFirst("^%PDF-[0-9.]+\\s*", "").trim();
      if (!s.isEmpty() && !s.startsWith("%PDF") && !s.contains("endobj") && !s.contains("endstream") && !s.contains("/Type") && !s.contains("xref")) {
        int letters = 0;
        for (int i = 0; i < s.length(); i++) {
          if (Character.isLetter(s.charAt(i))) letters++;
        }
        if (letters >= s.length() / 2) {
          if (out.length() > 0) out.append(' ');
          int room = maxChars - out.length();
          out.append(s.length() > room ? s.substring(0, room) : s);
        }
      }
    }
    run.setLength(0);
  }

  private static String queryDisplayName(ContentResolver cr, Uri uri) {
    try (Cursor c = cr.query(uri, new String[]{ OpenableColumns.DISPLAY_NAME }, null, null, null)) {
      if (c != null && c.moveToFirst()) {
        String n = c.getString(0);
        if (n != null && !n.trim().isEmpty()) return n.trim();
      }
    } catch (Exception ignored) { }
    String last = uri.getLastPathSegment();
    return last == null ? "" : last.replaceAll("^.*/", "");
  }

  private static long querySize(ContentResolver cr, Uri uri) {
    try (Cursor c = cr.query(uri, new String[]{ OpenableColumns.SIZE }, null, null, null)) {
      if (c != null && c.moveToFirst() && !c.isNull(0)) return Math.max(0L, c.getLong(0));
    } catch (Exception ignored) { }
    return 0L;
  }

  static String formatSize(long bytes) {
    if (bytes < 1024) return bytes + " B";
    if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
    return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
  }

  private FileAttachment() {}
}
