package com.myraa.mobile;

import java.math.BigInteger;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * High-speed deterministic mathematician engine (<2ms on device) for Vishal Jarvis.
 * Solves scientific expressions, trig (deg/rad), logs, factorials, nCr/nPr, linear & quadratic
 * equations (real + complex roots), 2x2 linear systems, prime checks & factorizations,
 * GCD/LCM, EMI/SI/CI finance formulas, and statistics so Jarvis never makes arithmetic errors.
 */
final class MathEngine {
  private static final Pattern MATH_QUERY = Pattern.compile(
    "(?iu)(\\b(math|maths|mathematics|solve|equation|quadratic|linear|polynomial|algebra|calculus|"
    + "derivative|differentiate|integral|integrate|limit|matrix|determinant|eigenvalue|vector|"
    + "trigonometry|sin|cos|tan|sec|cosec|cot|log|ln|sqrt|cbrt|factorial|permutation|combination|"
    + "ncr|npr|probability|theorem|proof|factor|factorize|prime|gcd|hcf|lcm|emi|compound\\s+interest|"
    + "simple\\s+interest|percentage|ratio|proportion|mean|median|mode|standard\\s+deviation|"
    + "variance|geometry|area|volume|perimeter|pythagoras|hypotenuse|binomial|series|sequence|ap|gp|"
    + "logarithm|exponent|modulo|remainder|complex\\s+number|plot\\s+graph|graph\\s+of)\\b"
    + "|অঙ্ক|অংক|গণিত|ম্যাথ|সমাধান|সমীকরণ|বর্গমূল|ঘনমূল|লসাগু|গসাগু|উৎপাদক|মৌলিক\\s+সংখ্যা|"
    + "চক্রবৃদ্ধি|সরল\\s+সুদ|শতকরা|ত্রিকোণমিতি|ক্যালকুলাস|অবকলন|সমাকলন|ক্ষেত্রফল|আয়তন|আয়তন|পরিসীমা|গড়|গড়|মধ্যমা)");

  private MathEngine() {}

  static boolean isMathRequest(String prompt) {
    if (prompt == null || prompt.trim().isEmpty()) return false;
    String norm = normalize(prompt);
    if (MATH_QUERY.matcher(norm).find()) return true;
    // Also match direct arithmetic/algebraic expressions like "2x + 5 = 17" or "(45 * 18) / 3"
    if (norm.matches(".*\\d\\s*[+\\-*/^]\\s*\\d.*")) return true;
    if (norm.matches(".*\\d*\\s*[a-z]\\s*(?:\\^\\s*2)?\\s*[+\\-]\\s*\\d.*=.*")) return true;
    return false;
  }

  /** Attempts an instant exact deterministic solution; returns empty string if symbolic LLM reasoning is needed. */
  static String solve(String rawInput) {
    if (rawInput == null || rawInput.trim().isEmpty()) return "";
    String norm = normalize(rawInput);
    String lower = norm.toLowerCase(Locale.US);

    // 1. 2x2 system of linear equations (e.g. "2x + 3y = 13, x - y = -1")
    String sys = trySolve2x2System(lower);
    if (!sys.isEmpty()) return sys;

    // 2. Quadratic equation (ax^2 + bx + c = d)
    String quad = trySolveQuadratic(lower);
    if (!quad.isEmpty()) return quad;

    // 3. Linear equation (ax + b = cx + d)
    String lin = trySolveLinear(lower);
    if (!lin.isEmpty()) return lin;

    // 4. Matrix determinant (2x2 or 3x3)
    String det = tryMatrixDeterminant(lower);
    if (!det.isEmpty()) return det;

    // 5. Calculus: numerical derivative d/dx at x = a, and definite integral from a to b
    String calc = tryCalculus(lower);
    if (!calc.isEmpty()) return calc;

    // 6. Prime check & prime factorization
    String prime = tryPrimeOrFactor(lower);
    if (!prime.isEmpty()) return prime;

    // 7. GCD / HCF & LCM
    String gcdLcm = tryGcdLcm(lower);
    if (!gcdLcm.isEmpty()) return gcdLcm;

    // 8. EMI / Compound Interest / Simple Interest
    String fin = tryFinance(lower);
    if (!fin.isEmpty()) return fin;

    // 9. Statistics (mean / median / std dev)
    String stats = tryStatistics(lower);
    if (!stats.isEmpty()) return stats;

    // 10. Scientific expression evaluator (trig, log, sqrt, factorial, nCr, nPr, powers, arithmetic)
    String sci = tryScientificExpression(lower);
    if (!sci.isEmpty()) return sci;

    return "";
  }

  static String normalize(String input) {
    if (input == null) return "";
    StringBuilder sb = new StringBuilder(input.length());
    for (int i = 0; i < input.length(); i++) {
      char c = input.charAt(i);
      if (c >= '০' && c <= '৯') sb.append((char) ('0' + (c - '০')));
      else if (c == '×') sb.append('*');
      else if (c == '÷') sb.append('/');
      else if (c == '−' || c == '–' || c == '—') sb.append('-');
      else if (c == '²') sb.append("^2");
      else if (c == '³') sb.append("^3");
      else if (c == '√') sb.append("sqrt");
      else if (c == 'π') sb.append("pi");
      else sb.append(c);
    }
    return sb.toString()
      .replace("বর্গমূল", " sqrt ")
      .replace("ঘনমূল", " cbrt ")
      .replace("ফ্যাক্টোরিয়াল", "!")
      .replace("ফ্যাক্টোরিয়াল", "!")
      .replace("গুণ", " * ")
      .replace("ভাগ", " / ")
      .replace("যোগ", " + ")
      .replace("বিয়োগ", " - ")
      .replace("বিয়োগ", " - ")
      .replaceAll("(?i)\\binto\\b|\\btimes\\b", " * ")
      .replaceAll("(?i)\\bdivided\\s+by\\b", " / ")
      .replaceAll("(?i)\\bplus\\b", " + ")
      .replaceAll("(?i)\\bminus\\b", " - ")
      .replaceAll("\\s+", " ")
      .trim();
  }

  // --------------------------------------------------------- 2x2 Linear System
  private static String trySolve2x2System(String text) {
    Matcher m = Pattern.compile(
      "([+-]?\\s*\\d*(?:\\.\\d+)?\\s*x\\s*[+-]\\s*\\d*(?:\\.\\d+)?\\s*y\\s*=\\s*[+-]?\\s*\\d+(?:\\.\\d+)?)"
      + "\\s*(?:,|;|and|এবং|ও|\\n)\\s*"
      + "([+-]?\\s*\\d*(?:\\.\\d+)?\\s*x\\s*[+-]\\s*\\d*(?:\\.\\d+)?\\s*y\\s*=\\s*[+-]?\\s*\\d+(?:\\.\\d+)?)"
    ).matcher(text);
    if (!m.find()) return "";
    double[] e1 = parse2VarLinear(m.group(1));
    double[] e2 = parse2VarLinear(m.group(2));
    if (e1 == null || e2 == null) return "";
    double det = e1[0] * e2[1] - e2[0] * e1[1];
    if (Math.abs(det) < 1e-12) {
      double dx = e1[2] * e2[1] - e2[2] * e1[1];
      return Math.abs(dx) < 1e-12
        ? "System has infinitely many solutions (dependent equations)."
        : "System has no solution (parallel/inconsistent equations).";
    }
    double x = (e1[2] * e2[1] - e2[2] * e1[1]) / det;
    double y = (e1[0] * e2[2] - e2[0] * e1[2]) / det;
    return "System solution: x = " + fmt(x) + ", y = " + fmt(y);
  }

  private static double[] parse2VarLinear(String eq) {
    String clean = eq.replaceAll("\\s+", "");
    String[] sides = clean.split("=");
    if (sides.length != 2) return null;
    Matcher mx = Pattern.compile("([+-]?\\d*(?:\\.\\d+)?)x").matcher(sides[0]);
    Matcher my = Pattern.compile("([+-]?\\d*(?:\\.\\d+)?)y").matcher(sides[0]);
    if (!mx.find() || !my.find()) return null;
    try {
      double a = parseCoeff(mx.group(1));
      double b = parseCoeff(my.group(1));
      double c = Double.parseDouble(sides[1]);
      return new double[] { a, b, c };
    } catch (NumberFormatException e) {
      return null;
    }
  }

  // --------------------------------------------------------- Quadratic Equation
  private static String trySolveQuadratic(String text) {
    if (!text.contains("^2")) return "";
    Matcher eqM = Pattern.compile("([+-]?[0-9a-z.\\^\\s+\\-]*[a-z]\\s*\\^\\s*2[0-9a-z.\\^\\s+\\-]*=[0-9a-z.\\^\\s+\\-]+)").matcher(text);
    if (!eqM.find()) return "";
    String eq = eqM.group(1).replaceAll("\\s+", "");
    int eqIdx = eq.indexOf('=');
    if (eqIdx <= 0 || eqIdx >= eq.length() - 1) return "";
    Matcher varM = Pattern.compile("([a-z])\\^2").matcher(eq);
    if (!varM.find()) return "";
    char var = varM.group(1).charAt(0);
    // Reject if a second variable is present
    if (eq.replaceAll("[^a-z]", "").replace(String.valueOf(var), "").length() > 0) return "";
    double[] lhs = parsePoly2(eq.substring(0, eqIdx), var);
    double[] rhs = parsePoly2(eq.substring(eqIdx + 1), var);
    if (lhs == null || rhs == null) return "";
    double a = lhs[0] - rhs[0];
    double b = lhs[1] - rhs[1];
    double c = lhs[2] - rhs[2];
    if (Math.abs(a) < 1e-12) return "";
    double disc = b * b - 4.0 * a * c;
    double vx = -b / (2.0 * a);
    double vy = a * vx * vx + b * vx + c;
    if (disc > 1e-12) {
      double sq = Math.sqrt(disc);
      double r1 = (-b + sq) / (2.0 * a);
      double r2 = (-b - sq) / (2.0 * a);
      return String.format(Locale.US,
        "Quadratic (%s%c² %s %s%c %s %s = 0): Discriminant Δ = %s, Real roots: %c₁ = %s, %c₂ = %s (Vertex: (%s, %s))",
        fmt(a), var, b >= 0 ? "+" : "-", fmt(Math.abs(b)), var, c >= 0 ? "+" : "-", fmt(Math.abs(c)),
        fmt(disc), var, fmt(r1), var, fmt(r2), fmt(vx), fmt(vy));
    } else if (Math.abs(disc) <= 1e-12) {
      return String.format(Locale.US,
        "Quadratic: Discriminant Δ = 0, Repeated real root: %c = %s (Vertex: (%s, %s))",
        var, fmt(vx), fmt(vx), fmt(vy));
    } else {
      double imag = Math.sqrt(-disc) / (2.0 * Math.abs(a));
      return String.format(Locale.US,
        "Quadratic: Discriminant Δ = %s (< 0), Complex roots: %c = %s ± %si",
        fmt(disc), var, fmt(vx), fmt(imag));
    }
  }

  // --------------------------------------------------------- Linear Equation
  private static String trySolveLinear(String text) {
    if (text.contains("^2") || text.contains("^3")) return "";
    Matcher eqM = Pattern.compile("([+-]?[0-9a-z.\\s+\\-]*[a-z][0-9a-z.\\s+\\-]*=[0-9a-z.\\s+\\-]+)").matcher(text);
    if (!eqM.find()) return "";
    String eq = eqM.group(1).replaceAll("\\s+", "");
    String vars = eq.replaceAll("[^a-z]", "");
    if (vars.isEmpty()) return "";
    char var = vars.charAt(0);
    if (vars.replace(String.valueOf(var), "").length() > 0) return "";
    int eqIdx = eq.indexOf('=');
    double[] lhs = parsePoly2(eq.substring(0, eqIdx), var);
    double[] rhs = parsePoly2(eq.substring(eqIdx + 1), var);
    if (lhs == null || rhs == null) return "";
    double a = lhs[1] - rhs[1];
    double c = rhs[2] - lhs[2];
    if (Math.abs(a) < 1e-12) {
      return Math.abs(c) < 1e-12 ? "Identity: infinitely many solutions." : "No solution (contradiction).";
    }
    return "Linear equation solution: " + var + " = " + fmt(c / a);
  }

  private static double[] parsePoly2(String side, char var) {
    if (side.isEmpty()) return null;
    double a = 0, b = 0, c = 0;
    String s = side.startsWith("+") || side.startsWith("-") ? side : "+" + side;
    Matcher term = Pattern.compile("([+-](?:\\d*(?:\\.\\d+)?(?:[a-z](?:\\^2)?)?|\\d+(?:\\.\\d+)?))").matcher(s);
    int matched = 0;
    while (term.find()) {
      String t = term.group(1);
      if (t.length() <= 1) continue;
      matched += t.length();
      try {
        if (t.endsWith(var + "^2")) {
          a += parseCoeff(t.substring(0, t.length() - 3));
        } else if (t.endsWith(String.valueOf(var))) {
          b += parseCoeff(t.substring(0, t.length() - 1));
        } else {
          c += Double.parseDouble(t);
        }
      } catch (NumberFormatException e) {
        return null;
      }
    }
    return matched == s.length() ? new double[] { a, b, c } : null;
  }

  private static double parseCoeff(String raw) {
    if (raw == null || raw.isEmpty() || "+".equals(raw)) return 1.0;
    if ("-".equals(raw)) return -1.0;
    return Double.parseDouble(raw);
  }

  // --------------------------------------------------------- Matrix Determinant (2x2 & 3x3)
  private static String tryMatrixDeterminant(String text) {
    if (!text.contains("det") && !text.contains("determinant")) return "";
    Matcher m = Pattern.compile("\\[\\s*(\\[[^\\]]+\\](?:\\s*,\\s*\\[[^\\]]+\\]){1,2})\\s*\\]").matcher(text);
    if (!m.find()) return "";
    Matcher rowM = Pattern.compile("\\[([^\\]]+)\\]").matcher(m.group(1));
    List<double[]> rows = new ArrayList<>();
    while (rowM.find()) {
      String[] parts = rowM.group(1).trim().split("[,\\s]+");
      double[] r = new double[parts.length];
      try {
        for (int i = 0; i < parts.length; i++) r[i] = Double.parseDouble(parts[i]);
      } catch (NumberFormatException e) {
        return "";
      }
      rows.add(r);
    }
    if (rows.size() == 2 && rows.get(0).length == 2 && rows.get(1).length == 2) {
      double a = rows.get(0)[0], b = rows.get(0)[1];
      double c = rows.get(1)[0], d = rows.get(1)[1];
      double det = a * d - b * c;
      return "2×2 Matrix Determinant = " + fmt(det);
    }
    if (rows.size() == 3 && rows.get(0).length == 3 && rows.get(1).length == 3 && rows.get(2).length == 3) {
      double[] r0 = rows.get(0), r1 = rows.get(1), r2 = rows.get(2);
      double det = r0[0] * (r1[1] * r2[2] - r1[2] * r2[1])
        - r0[1] * (r1[0] * r2[2] - r1[2] * r2[0])
        + r0[2] * (r1[0] * r2[1] - r1[1] * r2[0]);
      return "3×3 Matrix Determinant = " + fmt(det);
    }
    return "";
  }

  // --------------------------------------------------------- Calculus: Derivative at x=a & Definite Integral
  private static String tryCalculus(String text) {
    // Derivative at a point: "derivative of x^3 + 2x at x = 4" or "d/dx sin(x) at x=0"
    Matcher dm = Pattern.compile(
      "(?:derivative\\s+of|differentiate|d/dx)\\s+([^,]+?)\\s+(?:at|when)\\s+x\\s*=\\s*([+-]?(?:\\d+(?:\\.\\d+)?|pi|e))"
    ).matcher(text);
    if (dm.find()) {
      String expr = dm.group(1).trim().replaceAll("\\s+with\\s+respect\\s+to\\s+x$", "").trim();
      try {
        double x0 = evaluateExpression(dm.group(2).trim());
        double h = 1e-5;
        double fPlus = evaluateExpressionAt(expr, x0 + h);
        double fMinus = evaluateExpressionAt(expr, x0 - h);
        double deriv = (fPlus - fMinus) / (2.0 * h);
        if (Double.isFinite(deriv)) {
          return "Numerical derivative d/dx(" + expr + ") at x = " + fmt(x0) + " is " + fmt(deriv);
        }
      } catch (Exception ignored) {}
    }

    // Definite integral via composite Simpson's rule: "integrate x^2 from 0 to 3"
    Matcher im = Pattern.compile(
      "(?:integrate|integral\\s+of)\\s+(.+?)\\s+(?:dx\\s+)?from\\s+(?:x\\s*=\\s*)?([+-]?(?:[\\d.]+|pi|e)(?:\\s*/\\s*\\d+)?)\\s+to\\s+(?:x\\s*=\\s*)?([+-]?(?:[\\d.]+|pi|e)(?:\\s*/\\s*\\d+)?)"
    ).matcher(text);
    if (im.find()) {
      String expr = im.group(1).trim().replaceAll("\\s*dx$", "").trim();
      try {
        double a = evaluateExpression(im.group(2).trim());
        double b = evaluateExpression(im.group(3).trim());
        int n = 400; // even sub-intervals for Simpson's rule
        double h = (b - a) / n;
        double sum = evaluateExpressionAt(expr, a) + evaluateExpressionAt(expr, b);
        for (int i = 1; i < n; i++) {
          double x = a + i * h;
          sum += (i % 2 == 0 ? 2.0 : 4.0) * evaluateExpressionAt(expr, x);
        }
        double integral = (h / 3.0) * sum;
        if (Double.isFinite(integral)) {
          return "Definite integral ∫[" + fmt(a) + " to " + fmt(b) + "] (" + expr + ") dx = " + fmt(integral);
        }
      } catch (Exception ignored) {}
    }
    return "";
  }

  // --------------------------------------------------------- Prime & Factorization
  private static String tryPrimeOrFactor(String text) {
    boolean asksPrime = text.contains("prime") || text.contains("মৌলিক");
    boolean asksFactor = text.contains("factor") || text.contains("উৎপাদক");
    if (!asksPrime && !asksFactor) return "";
    Matcher numM = Pattern.compile("\\b(\\d{1,12})\\b").matcher(text);
    if (!numM.find()) return "";
    long n = Long.parseLong(numM.group(1));
    if (n < 2) return n + " is neither prime nor composite.";
    List<Long> factors = primeFactors(n);
    boolean isPrime = factors.size() == 1 && factors.get(0) == n;
    if (isPrime) {
      return n + " is a PRIME number (no divisors other than 1 and " + n + ").";
    }
    return n + " is COMPOSITE. Prime factorization: " + n + " = " + formatFactorization(factors);
  }

  static List<Long> primeFactors(long n) {
    List<Long> res = new ArrayList<>();
    long rem = n;
    while (rem % 2 == 0) { res.add(2L); rem /= 2; }
    for (long d = 3; d * d <= rem; d += 2) {
      while (rem % d == 0) { res.add(d); rem /= d; }
    }
    if (rem > 1) res.add(rem);
    return res;
  }

  private static String formatFactorization(List<Long> factors) {
    Map<Long, Integer> counts = new LinkedHashMap<>();
    for (long f : factors) counts.put(f, counts.getOrDefault(f, 0) + 1);
    StringBuilder sb = new StringBuilder();
    for (Map.Entry<Long, Integer> e : counts.entrySet()) {
      if (sb.length() > 0) sb.append(" × ");
      sb.append(e.getKey());
      if (e.getValue() > 1) sb.append('^').append(e.getValue());
    }
    return sb.toString();
  }

  // --------------------------------------------------------- GCD / HCF & LCM
  private static String tryGcdLcm(String text) {
    boolean wantGcd = text.contains("gcd") || text.contains("hcf") || text.contains("গসাগু");
    boolean wantLcm = text.contains("lcm") || text.contains("লসাগু");
    if (!wantGcd && !wantLcm) return "";
    List<Long> nums = extractIntegers(text);
    if (nums.size() < 2 || nums.size() > 20) return "";
    long g = nums.get(0);
    BigInteger l = BigInteger.valueOf(Math.abs(nums.get(0)));
    for (int i = 1; i < nums.size(); i++) {
      long v = Math.abs(nums.get(i));
      if (v == 0) continue;
      g = gcd(g, v);
      BigInteger bv = BigInteger.valueOf(v);
      l = l.divide(l.gcd(bv)).multiply(bv);
    }
    StringBuilder sb = new StringBuilder();
    if (wantGcd) sb.append("GCD / HCF = ").append(g);
    if (wantLcm) {
      if (sb.length() > 0) sb.append(", ");
      sb.append("LCM = ").append(l);
    }
    if (!wantLcm) sb.append(" (LCM = ").append(l).append(")");
    else if (!wantGcd) sb.append(" (GCD / HCF = ").append(g).append(")");
    return sb.toString();
  }

  private static long gcd(long a, long b) {
    a = Math.abs(a); b = Math.abs(b);
    while (b != 0) { long t = a % b; a = b; b = t; }
    return a;
  }

  // --------------------------------------------------------- EMI / SI / CI Finance
  private static String tryFinance(String text) {
    boolean isEmi = text.contains("emi") || text.contains("loan") || text.contains("লোন");
    boolean isCi = text.contains("compound") || text.contains("চক্রবৃদ্ধি");
    boolean isSi = text.contains("simple interest") || text.contains("সরল সুদ");
    if (!isEmi && !isCi && !isSi) return "";

    Matcher rateM = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*%").matcher(text);
    Matcher timeM = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(years?|yrs?|বছর|months?|মাস)").matcher(text);
    if (!rateM.find() || !timeM.find()) return "";
    double rate = Double.parseDouble(rateM.group(1));
    double timeVal = Double.parseDouble(timeM.group(1));
    String timeUnit = timeM.group(2);
    boolean inMonths = timeUnit.startsWith("month") || timeUnit.contains("মাস");

    // Pick principal as the largest number distinct from rate/time
    double principal = -1;
    Matcher allNum = Pattern.compile("(\\d+(?:,\\d+)*(?:\\.\\d+)?)").matcher(text);
    while (allNum.find()) {
      double v = Double.parseDouble(allNum.group(1).replace(",", ""));
      if (v > principal && Math.abs(v - rate) > 1e-6 && Math.abs(v - timeVal) > 1e-6) {
        principal = v;
      }
    }
    if (principal <= 0) return "";

    if (isEmi) {
      int months = inMonths ? (int) Math.round(timeVal) : (int) Math.round(timeVal * 12.0);
      if (months <= 0) return "";
      double r = rate / 12.0 / 100.0;
      double emi = r == 0 ? principal / months
        : (principal * r * Math.pow(1 + r, months)) / (Math.pow(1 + r, months) - 1);
      double total = emi * months;
      double interest = total - principal;
      return String.format(Locale.US,
        "Loan EMI (P=%s, %s%% p.a., %d months): Monthly EMI = %s, Total Interest = %s, Total Payment = %s",
        fmt(principal), fmt(rate), months, fmt2(emi), fmt2(interest), fmt2(total));
    }
    double years = inMonths ? timeVal / 12.0 : timeVal;
    if (isCi) {
      int n = text.contains("monthly") ? 12 : text.contains("quarterly") ? 4 : text.contains("half") ? 2 : 1;
      double amount = principal * Math.pow(1 + (rate / 100.0) / n, n * years);
      double ci = amount - principal;
      return String.format(Locale.US,
        "Compound Interest (P=%s, R=%s%%, T=%s yr): CI = %s, Total Amount = %s",
        fmt(principal), fmt(rate), fmt(years), fmt2(ci), fmt2(amount));
    }
    double si = (principal * rate * years) / 100.0;
    return String.format(Locale.US,
      "Simple Interest (P=%s, R=%s%%, T=%s yr): SI = %s, Total Amount = %s",
      fmt(principal), fmt(rate), fmt(years), fmt2(si), fmt2(principal + si));
  }

  // --------------------------------------------------------- Statistics
  private static String tryStatistics(String text) {
    boolean want = text.contains("mean") || text.contains("average") || text.contains("median")
      || text.contains("standard deviation") || text.contains("variance")
      || text.contains("গড়") || text.contains("গড়") || text.contains("মধ্যমা");
    if (!want) return "";
    List<Double> vals = new ArrayList<>();
    Matcher m = Pattern.compile("(?<![a-z])(-?\\d+(?:\\.\\d+)?)").matcher(text);
    while (m.find() && vals.size() < 100) {
      vals.add(Double.parseDouble(m.group(1)));
    }
    if (vals.size() < 2) return "";
    double sum = 0;
    for (double v : vals) sum += v;
    double mean = sum / vals.size();
    List<Double> sorted = new ArrayList<>(vals);
    Collections.sort(sorted);
    int n = sorted.size();
    double median = (n % 2 == 1) ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0;
    double varSum = 0;
    for (double v : vals) varSum += (v - mean) * (v - mean);
    double popStd = Math.sqrt(varSum / n);
    return String.format(Locale.US,
      "Stats (n=%d): Sum = %s, Mean = %s, Median = %s, Std Dev (σ) = %s, Min = %s, Max = %s",
      n, fmt(sum), fmt(mean), fmt(median), fmt(popStd), fmt(sorted.get(0)), fmt(sorted.get(n - 1)));
  }

  // --------------------------------------------------------- Scientific Expression Parser
  private static String tryScientificExpression(String text) {
    // Convert "30 deg" / "30°" inside trig calls like sin(30°) -> sind(30)
    String expr = text
      .replaceAll("\\b(sin|cos|tan)\\s*\\(\\s*([^)]+?)\\s*(?:°|deg(?:rees?)?)\\s*\\)", "$1d($2)")
      .replaceAll("\\b(sin|cos|tan)\\s+(\\d+(?:\\.\\d+)?)\\s*(?:°|deg(?:rees?)?)\\b", "$1d($2)")
      .replaceAll("\\b(sin|cos|tan|sqrt|cbrt|ln|log10|log2|log|abs|exp)\\s+(\\d+(?:\\.\\d+)?)\\b", "$1($2)")
      .replaceAll("(\\d+)\\s*[cC]\\s*(\\d+)", "ncr($1,$2)")
      .replaceAll("(\\d+)\\s*[pP]\\s*(\\d+)", "npr($1,$2)");

    // Extract candidate expression containing scientific tokens or operators
    Matcher m = Pattern.compile(
      "((?:(?:sin|cos|tan|asin|acos|atan|sind|cosd|tand|sinh|cosh|tanh|sqrt|cbrt|abs|ln|log10|log2|log|exp|floor|ceil|round|ncr|npr|pi|e)\\b|[\\(\\d])"
      + "[a-z0-9.,\\s+\\-*/^%!\\(\\)]*(?:[\\d\\)!]|\\bpi\\b|\\be\\b))"
    ).matcher(expr);

    String bestExpr = "";
    double bestVal = Double.NaN;
    while (m.find()) {
      String cand = m.group(1).trim();
      if (cand.length() < 2) continue;
      // Must contain an operator, factorial, or function call (never evaluate plain years/phone numbers)
      boolean hasOp = cand.matches(".*[+\\-*/^%!].*")
        || cand.matches(".*\\b(sin|cos|tan|asin|acos|atan|sind|cosd|tand|sinh|cosh|tanh|sqrt|cbrt|abs|ln|log10|log2|log|exp|ncr|npr)\\s*\\(.*");
      if (!hasOp) continue;
      // Skip if contains unknown alphabetic words
      String stripped = cand.replaceAll("\\b(sin|cos|tan|asin|acos|atan|sind|cosd|tand|sinh|cosh|tanh|sqrt|cbrt|abs|ln|log10|log2|log|exp|floor|ceil|round|ncr|npr|pi|e)\\b", "");
      if (stripped.matches(".*[a-z].*")) continue;
      try {
        double val = evaluateExpression(cand);
        if (!Double.isNaN(val) && !Double.isInfinite(val)) {
          if (cand.length() > bestExpr.length()) {
            bestExpr = cand;
            bestVal = val;
          }
        }
      } catch (Exception ignored) {}
    }
    if (!bestExpr.isEmpty() && !Double.isNaN(bestVal)) {
      return bestExpr + " = " + fmt(bestVal);
    }
    return "";
  }

  static double evaluateExpression(String expr) {
    return new ExprParser(expr, Double.NaN).parseAll();
  }

  static double evaluateExpressionAt(String expr, double xVal) {
    return new ExprParser(expr, xVal).parseAll();
  }

  private static final class ExprParser {
    private final String s;
    private final double xVal;
    private int pos;

    ExprParser(String raw, double xVal) {
      this.s = raw.replaceAll("\\s+", "");
      this.xVal = xVal;
    }

    double parseAll() {
      double v = parseAddSub();
      if (pos != s.length()) throw new IllegalArgumentException("Unexpected trailing token at " + pos);
      return v;
    }

    private double parseAddSub() {
      double v = parseMulDiv();
      while (pos < s.length()) {
        char c = s.charAt(pos);
        if (c == '+') { pos++; v += parseMulDiv(); }
        else if (c == '-') { pos++; v -= parseMulDiv(); }
        else break;
      }
      return v;
    }

    private double parseMulDiv() {
      double v = parsePower();
      while (pos < s.length()) {
        char c = s.charAt(pos);
        if (c == '*') { pos++; v *= parsePower(); }
        else if (c == '/') { pos++; v /= parsePower(); }
        else if (c == '%') { pos++; v %= parsePower(); }
        else if (c == '(' || Character.isLetter(c)) {
          // Implicit multiplication: 2pi, 3(4+5), 2sqrt(9)
          v *= parsePower();
        } else break;
      }
      return v;
    }

    private double parsePower() {
      double base = parseUnary();
      if (pos < s.length() && s.charAt(pos) == '^') {
        pos++;
        double exp = parsePower(); // right-associative
        return Math.pow(base, exp);
      }
      return base;
    }

    private double parseUnary() {
      if (pos < s.length() && s.charAt(pos) == '+') { pos++; return parseUnary(); }
      if (pos < s.length() && s.charAt(pos) == '-') { pos++; return -parseUnary(); }
      return parsePostfix();
    }

    private double parsePostfix() {
      double v = parsePrimary();
      while (pos < s.length() && s.charAt(pos) == '!') {
        pos++;
        v = factorial(v);
      }
      return v;
    }

    private double parsePrimary() {
      if (pos >= s.length()) throw new IllegalArgumentException("Unexpected end");
      char c = s.charAt(pos);
      if (c == '(') {
        pos++;
        double v = parseAddSub();
        if (pos >= s.length() || s.charAt(pos) != ')') throw new IllegalArgumentException("Missing ')'");
        pos++;
        return v;
      }
      if ((c >= '0' && c <= '9') || c == '.') {
        int start = pos;
        while (pos < s.length() && ((s.charAt(pos) >= '0' && s.charAt(pos) <= '9') || s.charAt(pos) == '.')) pos++;
        return Double.parseDouble(s.substring(start, pos));
      }
      if (Character.isLetter(c)) {
        int start = pos;
        while (pos < s.length() && (Character.isLetterOrDigit(s.charAt(pos)))) pos++;
        String name = s.substring(start, pos).toLowerCase(Locale.US);
        if ("pi".equals(name)) return Math.PI;
        if ("e".equals(name)) return Math.E;
        if ("x".equals(name) && !Double.isNaN(xVal)) return xVal;
        if (pos >= s.length() || s.charAt(pos) != '(') throw new IllegalArgumentException("Expected '(' after " + name);
        pos++; // '('
        List<Double> args = new ArrayList<>();
        args.add(parseAddSub());
        while (pos < s.length() && s.charAt(pos) == ',') {
          pos++;
          args.add(parseAddSub());
        }
        if (pos >= s.length() || s.charAt(pos) != ')') throw new IllegalArgumentException("Missing ')' for " + name);
        pos++;
        return applyFunc(name, args);
      }
      throw new IllegalArgumentException("Unexpected char: " + c);
    }

    private double applyFunc(String fn, List<Double> a) {
      double x = a.get(0);
      switch (fn) {
        case "sin": return Math.sin(x);
        case "cos": return Math.cos(x);
        case "tan": return Math.tan(x);
        case "sind": return cleanTrig(Math.sin(Math.toRadians(x)));
        case "cosd": return cleanTrig(Math.cos(Math.toRadians(x)));
        case "tand": return cleanTrig(Math.tan(Math.toRadians(x)));
        case "asin": return Math.asin(x);
        case "acos": return Math.acos(x);
        case "atan": return Math.atan(x);
        case "sinh": return Math.sinh(x);
        case "cosh": return Math.cosh(x);
        case "tanh": return Math.tanh(x);
        case "sqrt": return Math.sqrt(x);
        case "cbrt": return Math.cbrt(x);
        case "abs": return Math.abs(x);
        case "ln": return Math.log(x);
        case "log":
        case "log10": return Math.log10(x);
        case "log2": return Math.log(x) / Math.log(2.0);
        case "exp": return Math.exp(x);
        case "floor": return Math.floor(x);
        case "ceil": return Math.ceil(x);
        case "round": return Math.rint(x);
        case "ncr": return a.size() >= 2 ? combination(x, a.get(1)) : Double.NaN;
        case "npr": return a.size() >= 2 ? permutation(x, a.get(1)) : Double.NaN;
        default: throw new IllegalArgumentException("Unknown func: " + fn);
      }
    }

    private static double cleanTrig(double v) {
      return Math.abs(v) < 1e-12 ? 0.0 : v;
    }

    private static double factorial(double x) {
      int n = (int) Math.round(x);
      if (Math.abs(x - n) > 1e-9 || n < 0 || n > 170) throw new IllegalArgumentException("Invalid factorial");
      double r = 1.0;
      for (int i = 2; i <= n; i++) r *= i;
      return r;
    }

    private static double combination(double nd, double rd) {
      int n = (int) Math.round(nd), r = (int) Math.round(rd);
      if (n < 0 || r < 0 || r > n || n > 170) return Double.NaN;
      r = Math.min(r, n - r);
      double res = 1.0;
      for (int i = 1; i <= r; i++) res = res * (n - r + i) / i;
      return Math.rint(res);
    }

    private static double permutation(double nd, double rd) {
      int n = (int) Math.round(nd), r = (int) Math.round(rd);
      if (n < 0 || r < 0 || r > n || n > 170) return Double.NaN;
      double res = 1.0;
      for (int i = 0; i < r; i++) res *= (n - i);
      return Math.rint(res);
    }
  }

  private static List<Long> extractIntegers(String text) {
    List<Long> out = new ArrayList<>();
    Matcher m = Pattern.compile("\\b(\\d{1,12})\\b").matcher(text);
    while (m.find()) out.add(Long.parseLong(m.group(1)));
    return out;
  }

  private static String fmt(double v) {
    if (Math.abs(v) < 1e-11) v = 0.0;
    if (Math.abs(v - Math.rint(v)) < 1e-9 && Math.abs(v) < 1e15) {
      return String.valueOf((long) Math.rint(v));
    }
    return String.format(Locale.US, "%.6f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
  }

  private static String fmt2(double v) {
    return String.format(Locale.US, "%.2f", v);
  }
}
