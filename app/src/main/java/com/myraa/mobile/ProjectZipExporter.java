package com.myraa.mobile;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Splits a single-file HTML5 Canvas Studio project into a clean multi-file web bundle
 * (index.html, style.css, script.js, README.md) and packages it into a standard .zip archive
 * ready to host directly on GitHub Pages, Netlify, or Vercel.
 */
final class ProjectZipExporter {
  private static final Pattern STYLE_BLOCK = Pattern.compile("(?is)<style\\b[^>]*>(.*?)</style>");
  private static final Pattern INLINE_SCRIPT_BLOCK = Pattern.compile("(?is)<script\\b(?![^>]*\\bsrc\\s*=)[^>]*>(.*?)</script>");
  private static final String THREE_LOCAL = "https://appassets.androidplatform.net/assets/canvas-three.js";
  private static final String THREE_CDN = "https://cdn.jsdelivr.net/npm/three@0.160.0/build/three.min.js";
  private static final String PHYSICS_LOCAL = "https://appassets.androidplatform.net/assets/canvas-physics.js";

  private ProjectZipExporter() {}

  /** Splits single-file HTML into standalone project files ready for zipping or hosting. */
  static Map<String, String> splitProject(String title, String rawHtml) {
    String safeTitle = (title == null || title.trim().isEmpty()) ? "Jarvis Studio Project" : title.trim();
    String html = rawHtml == null ? "" : rawHtml.trim();

    // Rewrite Jarvis offline Three.js URL to public CDN so exported ZIP runs on any desktop/web host
    html = html.replace(THREE_LOCAL, THREE_CDN);
    boolean usedPhysics = html.contains(PHYSICS_LOCAL) || html.contains("JarvisPhysics");
    if (html.contains(PHYSICS_LOCAL)) {
      html = html.replaceAll("(?is)<script\\b[^>]*canvas-physics\\.js[^>]*>\\s*</script>", "");
    }

    StringBuilder cssOut = new StringBuilder();
    Matcher styleMatcher = STYLE_BLOCK.matcher(html);
    StringBuffer afterStyle = new StringBuffer();
    while (styleMatcher.find()) {
      String block = styleMatcher.group(1);
      if (block != null && !block.trim().isEmpty()) {
        if (cssOut.length() > 0) cssOut.append("\n\n");
        cssOut.append(block.trim());
      }
      styleMatcher.appendReplacement(afterStyle, "");
    }
    styleMatcher.appendTail(afterStyle);
    String htmlStep = afterStyle.toString();

    StringBuilder jsOut = new StringBuilder();
    Matcher scriptMatcher = INLINE_SCRIPT_BLOCK.matcher(htmlStep);
    StringBuffer afterScript = new StringBuffer();
    while (scriptMatcher.find()) {
      String block = scriptMatcher.group(1);
      if (block != null && !block.trim().isEmpty()) {
        if (jsOut.length() > 0) jsOut.append("\n\n");
        jsOut.append(block.trim());
      }
      scriptMatcher.appendReplacement(afterScript, "");
    }
    scriptMatcher.appendTail(afterScript);
    String cleanedHtml = afterScript.toString().trim();

    boolean hasCss = cssOut.length() > 0;
    boolean hasJs = jsOut.length() > 0;
    String low = cleanedHtml.toLowerCase(Locale.ROOT);
    if (!low.contains("<html") && !low.contains("<!doctype")) {
      StringBuilder doc = new StringBuilder("<!doctype html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"UTF-8\">\n");
      doc.append("  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n");
      doc.append("  <title>").append(escapeHtml(safeTitle)).append("</title>\n");
      if (hasCss) doc.append("  <link rel=\"stylesheet\" href=\"./style.css\">\n");
      doc.append("</head>\n<body>\n").append(cleanedHtml).append("\n");
      if (hasJs) doc.append("  <script src=\"./script.js\"></script>\n");
      doc.append("</body>\n</html>\n");
      cleanedHtml = doc.toString();
    } else {
      if (hasCss) {
        String linkTag = "  <link rel=\"stylesheet\" href=\"./style.css\">\n";
        int headClose = cleanedHtml.toLowerCase(Locale.ROOT).indexOf("</head>");
        if (headClose >= 0) {
          cleanedHtml = cleanedHtml.substring(0, headClose) + linkTag + cleanedHtml.substring(headClose);
        } else {
          cleanedHtml = linkTag + cleanedHtml;
        }
      }
      if (hasJs) {
        String scriptTag = "  <script src=\"./script.js\"></script>\n";
        int bodyClose = cleanedHtml.toLowerCase(Locale.ROOT).lastIndexOf("</body>");
        if (bodyClose >= 0) {
          cleanedHtml = cleanedHtml.substring(0, bodyClose) + scriptTag + cleanedHtml.substring(bodyClose);
        } else {
          cleanedHtml = cleanedHtml + "\n" + scriptTag;
        }
      }
    }

    Map<String, String> files = new LinkedHashMap<>();
    files.put("index.html", cleanedHtml);
    if (hasCss) files.put("style.css", cssOut.toString() + "\n");
    if (hasJs) files.put("script.js", jsOut.toString() + "\n");
    StringBuilder readme = new StringBuilder();
    readme.append("# ").append(safeTitle).append("\n\n");
    readme.append("Exported from **Vishal Jarvis Coding Studio**.\n\n");
    readme.append("## How to run or publish\n");
    readme.append("1. Unzip this folder and open `index.html` in any modern browser.\n");
    readme.append("2. To publish live on the internet for free, drag this folder into **Netlify Drop** or push to **GitHub Pages**.\n");
    if (usedPhysics) {
      readme.append("\n> Note: This project uses JarvisPhysics 2D helpers. Keep the bundled physics script or use inside Jarvis Studio.\n");
    }
    files.put("README.md", readme.toString());
    return files;
  }

  /** Writes the multi-file ZIP bundle directly to an OutputStream (Android SAF Document). */
  static void writeZip(OutputStream out, String title, String rawHtml) throws IOException {
    Map<String, String> files = splitProject(title, rawHtml);
    try (ZipOutputStream zos = new ZipOutputStream(out)) {
      for (Map.Entry<String, String> entry : files.entrySet()) {
        zos.putNextEntry(new ZipEntry(entry.getKey()));
        zos.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
      }
      zos.finish();
    }
  }

  private static String escapeHtml(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }
}
