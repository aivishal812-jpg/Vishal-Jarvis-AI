package com.myraa.mobile;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Internal Brain Knowledge, Live News, Currency, Webpage Reader, and Math/Conversion Engine.
 * Researches and computes answers inside Vishal Jarvis without opening Chrome or external apps.
 */
final class KnowledgeClient {
    private static final String USER_AGENT = "VishalJarvis/1.0 (Android; KnowledgeEngine)";
    private static final int TIMEOUT_MS = 8500;

    private KnowledgeClient() {}

    static JSONObject research(String rawQuery) {
        JSONObject out = new JSONObject();
        String query = cleanSearchQuery(rawQuery);
        try {
            out.put("query", query);
            out.put("rawQuery", rawQuery == null ? "" : rawQuery.trim());

            String mathOrConv = evaluateMathOrConversion(rawQuery);
            if (!mathOrConv.isEmpty()) {
                out.put("calculation", mathOrConv);
            }

            JSONArray facts = new JSONArray();
            JSONArray sources = new JSONArray();

            // 1. Check if currency / crypto rate query
            if (looksLikeCurrencyQuery(rawQuery)) {
                String rateInfo = fetchLiveCurrencyInfo(rawQuery);
                if (!rateInfo.isEmpty()) {
                    facts.put(rateInfo);
                    sources.put("Live Exchange Rate API");
                }
            }

            // 2. Wikipedia Bengali & English Search + Summary
            if (!query.isEmpty()) {
                JSONObject bnWiki = fetchWikipediaSummary("bn", query);
                if (bnWiki != null) {
                    String extract = bnWiki.optString("extract").trim();
                    if (!extract.isEmpty()) {
                        facts.put("[Wikipedia BN - " + bnWiki.optString("title") + "] " + extract);
                        sources.put("bn.wikipedia.org");
                    }
                }

                JSONObject enWiki = fetchWikipediaSummary("en", query);
                if (enWiki != null) {
                    String extract = enWiki.optString("extract").trim();
                    if (!extract.isEmpty()) {
                        facts.put("[Wikipedia EN - " + enWiki.optString("title") + "] " + extract);
                        sources.put("en.wikipedia.org");
                    }
                }

                // 3. DuckDuckGo Instant Answer
                String ddg = fetchDuckDuckGoInstantAnswer(query);
                if (!ddg.isEmpty()) {
                    facts.put("[Instant Answer] " + ddg);
                    sources.put("DuckDuckGo Instant Answer");
                }
            }

            // 4. Google News RSS (Live news, cricket/sports scores, current affairs)
            JSONArray headlines = fetchGoogleNewsHeadlines(query.isEmpty() ? rawQuery : query);
            if (headlines.length() > 0) {
                out.put("headlines", headlines);
                sources.put("Google News Live RSS");
            }

            out.put("facts", facts);
            out.put("sources", sources);

            StringBuilder summary = new StringBuilder();
            if (!mathOrConv.isEmpty()) {
                summary.append("Calculation/Conversion: ").append(mathOrConv).append("\n");
            }
            for (int i = 0; i < facts.length(); i++) {
                summary.append(facts.optString(i)).append("\n");
            }
            if (headlines.length() > 0) {
                summary.append("Latest News/Updates:\n");
                for (int i = 0; i < Math.min(5, headlines.length()); i++) {
                    summary.append("- ").append(headlines.optString(i)).append("\n");
                }
            }
            String summaryText = summary.toString().trim();
            out.put("summary", summaryText.isEmpty()
                    ? "No external web snippet matched; answer directly from your own knowledge in natural Bengali."
                    : summaryText);
            out.put("ok", true);
        } catch (Exception e) {
            try {
                out.put("ok", false);
                out.put("error", e.getMessage() == null ? "research_failed" : e.getMessage());
            } catch (Exception ignored) {}
        }
        return out;
    }

    static JSONObject readWebpage(String urlStr) {
        JSONObject out = new JSONObject();
        try {
            String cleanUrl = urlStr == null ? "" : urlStr.trim();
            if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
                cleanUrl = "https://" + cleanUrl;
            }
            String html = httpGet(cleanUrl);
            if (html.isEmpty()) {
                out.put("ok", false);
                out.put("error", "Could not load webpage content.");
                return out;
            }
            String title = extractTag(html, "title");
            String bodyText = stripHtml(html);
            if (bodyText.length() > 4000) {
                bodyText = bodyText.substring(0, 4000) + "...";
            }
            out.put("ok", true);
            out.put("url", cleanUrl);
            out.put("title", title);
            out.put("text", bodyText);
        } catch (Exception e) {
            try {
                out.put("ok", false);
                out.put("error", e.getMessage() == null ? "webpage_read_failed" : e.getMessage());
            } catch (Exception ignored) {}
        }
        return out;
    }

    static String cleanSearchQuery(String raw) {
        if (raw == null) return "";
        String q = normalizeDigits(raw).trim();
        q = q.replaceAll("(?i)\\b(tell me about|who is|what is|search about|find info on|ke|kake bole|sombondhe bolo|bapare bolo|er bapare bolo|er sombondhe bolo|সম্পর্কে বলো|ব্যাপারে বলো|কে ছিলেন|কে|কী|কি|জানাও|বলো)\\b", " ");
        q = q.replaceAll("[?।!]+", " ").replaceAll("\\s+", " ").trim();
        return q.isEmpty() ? raw.trim() : q;
    }

    static String normalizeDigits(String input) {
        if (input == null) return "";
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c >= '০' && c <= '৯') {
                sb.append((char) ('0' + (c - '০')));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    static String evaluateMathOrConversion(String rawInput) {
        if (rawInput == null || rawInput.trim().isEmpty()) return "";
        String text = normalizeDigits(rawInput).toLowerCase(Locale.US).trim();

        // 1. Percentage / GST / Discount patterns:
        // e.g., "1500 টাকার 18% GST কত", "18% of 1500", "1500 er 18%"
        Matcher pctOf = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*%\\s*(?:of|on|gst on|discount on)\\s*(\\d+(?:\\.\\d+)?)").matcher(text);
        if (pctOf.find()) {
            double pct = Double.parseDouble(pctOf.group(1));
            double base = Double.parseDouble(pctOf.group(2));
            return formatPercentageResult(base, pct);
        }
        Matcher basePct = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:টাকার|টাকা|takar|taka|er|এর|on|of)?\\s*(\\d+(?:\\.\\d+)?)\\s*(?:%|শতাংশ|percent|পার্সেন্ট)").matcher(text);
        if (basePct.find()) {
            double base = Double.parseDouble(basePct.group(1));
            double pct = Double.parseDouble(basePct.group(2));
            return formatPercentageResult(base, pct);
        }

        // 2. Unit conversions (km <-> miles, kg <-> lb, c <-> f, inch <-> cm, feet <-> cm/m)
        Matcher unitM = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(km|kilometers?|কিমি|কিলোমিটার|miles?|মাইল|kg|kilos?|কেজি|lbs?|pounds?|পাউন্ড|°?c|celsius|সেলসিয়াস|°?f|fahrenheit|ফারেনহাইট|inch(?:es)?|ইঞ্চি|ft|feet|foot|ফুট|cm|সেমি|meters?|মিটার)\\s*(?:to|in|into|থেকে|মানে কত|কত)\\s*(km|kilometers?|কিমি|কিলোমিটার|miles?|মাইল|kg|kilos?|কেজি|lbs?|pounds?|পাউন্ড|°?c|celsius|সেলসিয়াস|°?f|fahrenheit|ফারেনহাইট|inch(?:es)?|ইঞ্চি|ft|feet|foot|ফুট|cm|সেমি|meters?|মিটার)").matcher(text);
        if (unitM.find()) {
            double val = Double.parseDouble(unitM.group(1));
            String from = canonicalUnit(unitM.group(2));
            String to = canonicalUnit(unitM.group(3));
            String conv = convertUnit(val, from, to);
            if (!conv.isEmpty()) return conv;
        }

        // 3. Full deterministic MathEngine (scientific expr, trig, logs, factorials, algebra, primes, GCD/LCM, EMI/CI/SI, stats)
        String exactMath = MathEngine.solve(rawInput);
        if (!exactMath.isEmpty()) {
            return exactMath;
        }

        // 4. Direct arithmetic fallback
        String expr = text
                .replace("গুণ", "*").replace("into", "*").replace("times", "*").replace("×", "*")
                .replace("ভাগ", "/").replace("divided by", "/").replace("÷", "/")
                .replace("যোগ", "+").replace("plus", "+")
                .replace("বিয়োগ", "-").replace("বিয়োগ", "-").replace("minus", "-");
        Matcher mathM = Pattern.compile("([\\(\\d][\\d\\.\\s\\+\\-\\*/\\^\\(\\)]*[\\d\\)])").matcher(expr);
        while (mathM.find()) {
            String candidate = mathM.group(1).trim();
            if (candidate.matches(".*[\\+\\-\\*/\\^].*") && candidate.replaceAll("[^\\d]", "").length() >= 2) {
                try {
                    double res = evalArithmetic(candidate);
                    if (!Double.isNaN(res) && !Double.isInfinite(res)) {
                        return candidate + " = " + trimNum(res);
                    }
                } catch (Exception ignored) {}
            }
        }
        return "";
    }

    private static String formatPercentageResult(double base, double pct) {
        double part = (base * pct) / 100.0;
        double plus = base + part;
        double minus = base - part;
        return String.format(Locale.US,
                "%s%% of %s = %s (Total with +%s%% / GST: %s, After -%s%% discount: %s)",
                trimNum(pct), trimNum(base), trimNum(part), trimNum(pct), trimNum(plus), trimNum(pct), trimNum(minus));
    }

    private static String canonicalUnit(String u) {
        if (u == null) return "";
        u = u.trim().toLowerCase(Locale.US);
        if (u.startsWith("km") || u.startsWith("kilo") || u.contains("কিমি") || u.contains("কিলোমিটার")) return "km";
        if (u.startsWith("mile") || u.contains("মাইল")) return "mile";
        if (u.equals("kg") || u.startsWith("kilo") || u.contains("কেজি")) return "kg";
        if (u.startsWith("lb") || u.startsWith("pound") || u.contains("পাউন্ড")) return "lb";
        if (u.equals("c") || u.equals("°c") || u.startsWith("cel") || u.contains("সেলসিয়াস")) return "c";
        if (u.equals("f") || u.equals("°f") || u.startsWith("fahr") || u.contains("ফারেনহাইট")) return "f";
        if (u.startsWith("inch") || u.contains("ইঞ্চি")) return "inch";
        if (u.equals("ft") || u.startsWith("feet") || u.startsWith("foot") || u.contains("ফুট")) return "ft";
        if (u.equals("cm") || u.contains("সেমি")) return "cm";
        if (u.startsWith("meter") || u.contains("মিটার")) return "m";
        return u;
    }

    private static String convertUnit(double v, String from, String to) {
        if (from.equals("km") && to.equals("mile")) return trimNum(v) + " km = " + trimNum(v * 0.621371) + " miles";
        if (from.equals("mile") && to.equals("km")) return trimNum(v) + " miles = " + trimNum(v * 1.60934) + " km";
        if (from.equals("kg") && to.equals("lb")) return trimNum(v) + " kg = " + trimNum(v * 2.20462) + " lbs";
        if (from.equals("lb") && to.equals("kg")) return trimNum(v) + " lbs = " + trimNum(v * 0.453592) + " kg";
        if (from.equals("c") && to.equals("f")) return trimNum(v) + "°C = " + trimNum((v * 9.0 / 5.0) + 32.0) + "°F";
        if (from.equals("f") && to.equals("c")) return trimNum(v) + "°F = " + trimNum((v - 32.0) * 5.0 / 9.0) + "°C";
        if (from.equals("inch") && to.equals("cm")) return trimNum(v) + " inch = " + trimNum(v * 2.54) + " cm";
        if (from.equals("cm") && to.equals("inch")) return trimNum(v) + " cm = " + trimNum(v / 2.54) + " inch";
        if (from.equals("ft") && to.equals("cm")) return trimNum(v) + " ft = " + trimNum(v * 30.48) + " cm";
        if (from.equals("ft") && to.equals("m")) return trimNum(v) + " ft = " + trimNum(v * 0.3048) + " m";
        if (from.equals("m") && to.equals("ft")) return trimNum(v) + " m = " + trimNum(v * 3.28084) + " ft";
        return "";
    }

    private static String trimNum(double d) {
        if (Math.abs(d - Math.round(d)) < 1e-9) {
            return String.valueOf(Math.round(d));
        }
        return String.format(Locale.US, "%.2f", d).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    static double evalArithmetic(final String str) {
        return new Object() {
            int pos = -1, ch;
            void nextChar() { ch = (++pos < str.length()) ? str.charAt(pos) : -1; }
            boolean eat(int charToEat) {
                while (ch == ' ') nextChar();
                if (ch == charToEat) { nextChar(); return true; }
                return false;
            }
            double parse() {
                nextChar();
                double x = parseExpression();
                if (pos < str.length()) throw new RuntimeException("Unexpected: " + (char) ch);
                return x;
            }
            double parseExpression() {
                double x = parseTerm();
                for (;;) {
                    if (eat('+')) x += parseTerm();
                    else if (eat('-')) x -= parseTerm();
                    else return x;
                }
            }
            double parseTerm() {
                double x = parseFactor();
                for (;;) {
                    if (eat('*')) x *= parseFactor();
                    else if (eat('/')) x /= parseFactor();
                    else return x;
                }
            }
            double parseFactor() {
                if (eat('+')) return parseFactor();
                if (eat('-')) return -parseFactor();
                double x;
                int startPos = this.pos;
                if (eat('(')) {
                    x = parseExpression();
                    eat(')');
                } else if ((ch >= '0' && ch <= '9') || ch == '.') {
                    while ((ch >= '0' && ch <= '9') || ch == '.') nextChar();
                    x = Double.parseDouble(str.substring(startPos, this.pos));
                } else {
                    throw new RuntimeException("Unexpected: " + (char) ch);
                }
                if (eat('^')) x = Math.pow(x, parseFactor());
                return x;
            }
        }.parse();
    }

    private static boolean looksLikeCurrencyQuery(String q) {
        if (q == null) return false;
        String lower = q.toLowerCase(Locale.US);
        return lower.matches(".*(dollar|usd|inr|bdt|euro|eur|pound|gbp|dirham|aed|ডলার|টাকা|রুপি|ইউরো|রেট|exchange rate|currency).*");
    }

    private static String fetchLiveCurrencyInfo(String rawQuery) {
        try {
            String jsonStr = httpGet("https://open.er-api.com/v6/latest/USD");
            if (jsonStr.isEmpty()) return "";
            JSONObject obj = new JSONObject(jsonStr);
            JSONObject rates = obj.optJSONObject("rates");
            if (rates == null) return "";
            double inr = rates.optDouble("INR", 0);
            double bdt = rates.optDouble("BDT", 0);
            double eur = rates.optDouble("EUR", 0);
            double gbp = rates.optDouble("GBP", 0);

            String norm = normalizeDigits(rawQuery);
            Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?)").matcher(norm);
            double amount = m.find() ? Double.parseDouble(m.group(1)) : 1.0;

            StringBuilder sb = new StringBuilder();
            sb.append(String.format(Locale.US, "Live Exchange Rates: 1 USD = %.2f INR | 1 USD = %.2f BDT", inr, bdt));
            if (eur > 0) sb.append(String.format(Locale.US, " | 1 EUR = %.2f INR", inr / eur));
            if (gbp > 0) sb.append(String.format(Locale.US, " | 1 GBP = %.2f INR", inr / gbp));
            if (amount > 1.0) {
                sb.append(String.format(Locale.US, " (For %s USD: %.2f INR / %.2f BDT)", trimNum(amount), amount * inr, amount * bdt));
            }
            return sb.toString();
        } catch (Exception ignored) {
            return "";
        }
    }

    private static JSONObject fetchWikipediaSummary(String lang, String query) {
        try {
            String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name());
            String searchUrl = "https://" + lang + ".wikipedia.org/w/api.php?action=query&list=search&srsearch="
                    + encoded + "&srlimit=1&format=json";
            String searchBody = httpGet(searchUrl);
            if (searchBody.isEmpty()) return null;
            JSONObject root = new JSONObject(searchBody);
            JSONObject qObj = root.optJSONObject("query");
            if (qObj == null) return null;
            JSONArray search = qObj.optJSONArray("search");
            if (search == null || search.length() == 0) return null;
            String title = search.getJSONObject(0).optString("title");
            if (title.isEmpty()) return null;

            String encodedTitle = URLEncoder.encode(title.replace(" ", "_"), StandardCharsets.UTF_8.name());
            String summaryUrl = "https://" + lang + ".wikipedia.org/api/rest_v1/page/summary/" + encodedTitle;
            String summaryBody = httpGet(summaryUrl);
            if (summaryBody.isEmpty()) return null;
            JSONObject sumObj = new JSONObject(summaryBody);
            String extract = sumObj.optString("extract").trim();
            if (extract.isEmpty()) return null;
            if (extract.length() > 900) {
                extract = extract.substring(0, 900) + "...";
            }
            JSONObject res = new JSONObject();
            res.put("title", sumObj.optString("title", title));
            res.put("extract", extract);
            return res;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String fetchDuckDuckGoInstantAnswer(String query) {
        try {
            String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name());
            String url = "https://api.duckduckgo.com/?q=" + encoded + "&format=json&no_html=1&skip_disambig=1";
            String body = httpGet(url);
            if (body.isEmpty()) return "";
            JSONObject obj = new JSONObject(body);
            String abstractText = obj.optString("AbstractText").trim();
            if (!abstractText.isEmpty()) return abstractText;
            String answer = obj.optString("Answer").trim();
            if (!answer.isEmpty()) return answer;
            return "";
        } catch (Exception ignored) {
            return "";
        }
    }

    private static JSONArray fetchGoogleNewsHeadlines(String query) {
        JSONArray arr = new JSONArray();
        try {
            String q = (query == null || query.trim().isEmpty()) ? "India news" : query.trim();
            String encoded = URLEncoder.encode(q, StandardCharsets.UTF_8.name());
            boolean hasBengali = q.matches(".*[\\u0980-\\u09FF].*");
            String url = hasBengali
                    ? "https://news.google.com/rss/search?q=" + encoded + "&hl=bn&gl=IN&ceid=IN:bn"
                    : "https://news.google.com/rss/search?q=" + encoded + "&hl=en-IN&gl=IN&ceid=IN:en";
            String xml = httpGet(url);
            if (xml.isEmpty()) return arr;
            Matcher itemM = Pattern.compile("<item>(.*?)</item>", Pattern.DOTALL).matcher(xml);
            int count = 0;
            while (itemM.find() && count < 5) {
                String itemXml = itemM.group(1);
                String title = decodeXmlEntities(extractTag(itemXml, "title"));
                String pubDate = extractTag(itemXml, "pubDate");
                if (!title.isEmpty()) {
                    arr.put(pubDate.isEmpty() ? title : (title + " (" + pubDate + ")"));
                    count++;
                }
            }
        } catch (Exception ignored) {}
        return arr;
    }

    private static String extractTag(String xml, String tag) {
        if (xml == null) return "";
        Matcher m = Pattern.compile("<" + tag + "[^>]*>(.*?)</" + tag + ">", Pattern.DOTALL | Pattern.CASE_INSENSITIVE).matcher(xml);
        if (m.find()) {
            return m.group(1).replaceAll("<!\\[CDATA\\[(.*?)\\]\\]>", "$1").trim();
        }
        return "";
    }

    private static String decodeXmlEntities(String s) {
        if (s == null) return "";
        return s.replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">");
    }

    private static String stripHtml(String html) {
        if (html == null) return "";
        String cleaned = html
                .replaceAll("(?is)<script[^>]*>.*?</script>", " ")
                .replaceAll("(?is)<style[^>]*>.*?</style>", " ")
                .replaceAll("(?is)<noscript[^>]*>.*?</noscript>", " ")
                .replaceAll("(?is)<[^>]+>", " ");
        return decodeXmlEntities(cleaned).replaceAll("\\s+", " ").trim();
    }

    private static String httpGet(String urlStr) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Accept", "application/json, text/xml, text/html, */*");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return "";
            InputStream in = conn.getInputStream();
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
                if (sb.length() > 180_000) break;
            }
            reader.close();
            return sb.toString();
        } catch (Exception ignored) {
            return "";
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
