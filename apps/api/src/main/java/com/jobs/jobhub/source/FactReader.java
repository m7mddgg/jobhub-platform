package com.jobs.jobhub.source;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Reads the text of a listing with plain rules. It never guesses: no match means that the fact stays unknown.
final class FactReader {
    private static final int MAX_NOTE = 220;
    private static final String COUNTRY = "(?:the )?(?:U\\.?S\\.?A?\\b\\.?|United States|America|U\\.?K\\b\\.?|United Kingdom|Great Britain|England|Ireland|Canad(?:a|ian)|"
            + "Australian?|New Zealand|Europe(?:an Union)?|E\\.?U\\b\\.?|EEA|German[y]?|France|French|Spain|Ital(?:y|ian)|Portugal|Netherlands|Belgium|"
            + "Switzerland|Austria|Sweden|Norway|Denmark|Finland|Poland|India|Pakistan|Bangladesh|Japan|(?:South )?Korea|China|Hong Kong|Taiwan|"
            + "Singapore|Malaysia|Indonesia|Philippines|Thailand|Vietnam|Brazil|Mexico|Argentina|Colombia|Chile|LATAM|Latin America|"
            + "South Africa|Nigeria|Kenya|Israel|Turkey|North America|Alabama|California|New York|Texas|Florida)";
    private static final Pattern OPEN = Pattern.compile("(?i)egypt|worldwide|\\bglobal|anywhere|any country|all countries|middle east|\\bmena\\b|\\bemea\\b|not required to|outside|preferred|a plus|bonus|ideally|e\\.g\\.|such as|including");
    private static final Pattern PLACE = Pattern.compile("(?:(?i:\\b(?:must|need to|needs to|have to|required to|only|applicants?|candidates?|participants?|open to)\\b)[^;]{0,70}"
            + "(?i:\\b(?:based|located|resid(?:e|es|ing|ents?)|liv(?:e|es|ing)|citizens?|authori[sz]ed to work|eligible to work|right to work|work authori[sz]ation)\\b)[^;]{0,25}\\b(?:(?i:in|of|within|from)) " + COUNTRY + ")"
            + "|(?:(?i:eligib\\w+|authori[sz]\\w+|(?:legal )?right) (?i:to work (?:legally )?in) " + COUNTRY + ")"
            + "|(?:\\b" + COUNTRY + "[- ](?i:based\\b(?! (?:company|companies|startup|team|client|firm|employer|organi[sz]ation|business))|only\\b|qualified|residents? (?:only|required)|citizens? (?:only|required)|citizenship))"
            + "|(?:(?i:\\blicen[sc]\\w*|\\badmi(?:ssion|tted)\\b|\\bbar\\b).{0,80}\\b(?:US|U\\.S\\.|United States|Canada|UK|U\\.K\\.|Australia)(?!\\w))"
            + "|(?:^(?i:location|eligible (?:countries|locations)|work location)\\s*:.{0,80}" + COUNTRY + ")");
    private static final Pattern MONEY = Pattern.compile("(?i)\\b(pay|paid|pays|payment|compensat\\w*|rate|rates|earn|earnings|honorarium|incentive)\\b|\\$\\s?\\d");
    private static final Pattern RECORDED_HOUR = Pattern.compile("(?i)\\bper (?:(?:recorded|audio|finished|approved|accepted|submitted|video) hour"
            + "|hour of (?:recorded|recording|approved|accepted|submitted|finished|usable|valid|audio|video|footage))");
    private static final String THING = "(?:task|submission|deliverable|clip|recording|item|video|photo|image|conversation|sample|assignment|problem|question|prompt)s?\\b";
    private static final Pattern PER_TASK = Pattern.compile("(?i)\\b(?:per|for each|for every) (?:(?:accepted|approved|completed|submitted|successful(?:ly completed)?|finished|valid|qualified) )?" + THING
            + "|\\bper[- ]task\\b|\\boutput-based\\b");
    private static final Pattern RATE_ONLY = Pattern.compile("(?i)\\b(?:hours?|minutes?|time|x|quality|feedback|review)\\b[^,;]{0,15}\\bper (?:task|submission|item|clip)");
    private static final Pattern AMOUNT = Pattern.compile("(?:US)?\\$\\s?(\\d[\\d,]*(?:\\.\\d+)?)(k)?(?:\\s*(?:-|–|—|to)\\s*(?:US)?\\$?\\s?(\\d[\\d,]*(?:\\.\\d+)?)(k)?)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern NOT_PAY = Pattern.compile("(?i)bonus|referral|refer a|up to \\$\\d+ (?:million|billion)|budget of|revenue|assets|reimburse|gift");
    private static final Pattern YEARS = Pattern.compile("(?i)(\\d{1,2})\\s*\\+?\\s*(?:(?:-|–|to)\\s*\\d{1,2}\\s*\\+?\\s*)?(?:years?|yrs?)\\b");
    private static final Pattern WORK = Pattern.compile("(?i)experien|practi[cs]|professional|hands-on|worked|working|background|industry|career|clinical");
    private static final Pattern NOT_WORK = Pattern.compile("(?i)years? (?:old|of age)|aged? \\d|at least 18|18 years|founded|we have|our team|over the (?:last|past)");
    private static final Pattern BEGINNER = Pattern.compile("(?i)\\bno (?:prior |previous |specific |professional |formal |special )?(?:\\w+ ){0,2}(?:experience|background|qualifications?) (?:is |are )?(?:needed|required|necessary)"
            + "|\\bentry[- ]level\\b|\\bbeginners? welcome|\\bno experience\\b");
    // "No prior AI experience is needed" is said to senior doctors and lawyers too.
    private static final Pattern ABOUT_AI = Pattern.compile("\\bAI\\b|(?i:annotation|machine learning|data label)");
    private static final Pattern ASKS = Pattern.compile("(?i)\\b(?:we(?:'|’)?re|we are|is|are) (?:looking for|seeking|hiring)\\b.{10,}[^:]$");
    private static final Pattern BACKGROUND = Pattern.compile("(?i)\\b(?:proven|strong|extensive|hands-on|demonstrated|prior|professional|significant) (?:[\\w-]+ ){0,3}(?:experience|background|track record)\\b"
            + "|\\bexperience (?:in|with|as)\\b|\\bbackground in\\b");
    private static final Pattern NOT_FOR = Pattern.compile("(?i)(?:isn['’]t|is not|not) (?:the right (?:role|fit)|a (?:good )?fit)\\b.{20,}");
    // For example "$7 per hour of recorded audio if you live in Thailand".
    private static final Pattern PAY_BY_PLACE = Pattern.compile("(?:per (?:hour|task)|/\\s?(?:hour|hr)|hourly|recorded audio)[^.]{0,30}?\\b(?:in|if you (?:live|are based) in) (?:the )?[A-Z]\\w+");
    private static final Pattern DIALECT = Pattern.compile("\\b(Egyptian|Gulf|Khaleeji|Levantine|Moroccan|Saudi|Iraqi|Algerian|Tunisian|Sudanese|Lebanese|Syrian|Jordanian|Palestinian|Emirati|Kuwaiti|Qatari|Yemeni|Libyan|Maghrebi|Modern Standard)[- ](?:Arabic|dialect)|\\bArabic\\s*\\(?[-–]?\\s*(Egypt|Saudi Arabia|UAE|Morocco|Levant\\w*|Gulf|Iraq|Algeria|Tunisia|Lebanon|Jordan|Sudan)\\b");
    private static final Map<String, String> DIALECT_OF = Map.ofEntries(Map.entry("Egypt", "Egyptian"),
            Map.entry("Saudi Arabia", "Saudi"), Map.entry("UAE", "Emirati"), Map.entry("Morocco", "Moroccan"), Map.entry("Iraq", "Iraqi"),
            Map.entry("Algeria", "Algerian"), Map.entry("Tunisia", "Tunisian"), Map.entry("Lebanon", "Lebanese"),
            Map.entry("Jordan", "Jordanian"), Map.entry("Sudan", "Sudanese"), Map.entry("Khaleeji", "Gulf"));
    private static final Pattern FLUENT = Pattern.compile("(?i)\\b(native|fluen\\w+|mother tongue|bilingual|proficien\\w+|C1|C2)\\b");
    private static final Pattern ONCE = Pattern.compile("(?i)\\bone[- ]time (?:payment|study|interview|project|task|session|gig|opportunity|recording)|\\blimit(?:ed to)? one per person"
            + "|\\bpaid (?:study|interview|survey)\\b|\\bfocus group\\b");
    private static final Pattern ONCE_TITLE = Pattern.compile("(?i)\\b(?:interview|study|survey|focus group)s?\\b");
    private static final Pattern ONGOING = Pattern.compile("(?i)ongoing|long[- ]term|hours? (?:per|a|/) ?week|weekly");
    private static final Pattern SIGN_UP = Pattern.compile("(?i)/(?:sign-?up|register|registration|join|waitlist|sign-?in|login)/?(?:[?#].*)?$");

    private FactReader() {}

    record Pay(BigDecimal min, BigDecimal max, String unit) {}

    static Facts read(String title, String text, Pay listed, List<String> languages, String degree, String weeklyHours, String link) {
        var lines = sentences(text);
        String recorded = first(lines, line -> MONEY.matcher(line).find() && RECORDED_HOUR.matcher(line).find());
        String perTask = first(lines, line -> MONEY.matcher(line).find() && PER_TASK.matcher(line).find() && !RATE_ONLY.matcher(line).find());
        var pay = listed;
        String unit = pay == null ? null : pay.unit();
        String payNote = null;
        boolean paidPerTask = false;
        if (pay == null) {
            // The number got lost on the way, but the text still has it.
            String line = first(lines, words -> MONEY.matcher(words).find() && AMOUNT.matcher(words).find() && !NOT_PAY.matcher(words).find());
            if (line != null) {
                pay = amount(line);
                unit = recorded == null ? unitOf(line) : "recorded_hour";
                payNote = line;
            }
        } else if (recorded != null) {
            unit = "recorded_hour";
            payNote = recorded;
        } else if ("hour".equals(unit) && perTask != null) {
            paidPerTask = true;
            payNote = perTask;
        }

        var rates = lines.stream().filter(line -> AMOUNT.matcher(line).find() && PAY_BY_PLACE.matcher(line).find()).limit(3).toList();
        if (!rates.isEmpty()) {
            String home = first(rates, line -> line.contains("Egypt"));
            if (home != null && amount(home) != null) pay = amount(home);
            payNote = String.join("\n", rates.stream().map(FactReader::note).toList());
        }

        String place = first(lines, line -> PLACE.matcher(line).find() && !OPEN.matcher(line).find());
        if (place == null && PLACE.matcher(title).find()) place = title;
        String beginner = first(lines, line -> BEGINNER.matcher(line).find() && !ABOUT_AI.matcher(line).find());
        String experience = first(lines, line -> YEARS.matcher(line).find() && WORK.matcher(line).find() && !NOT_WORK.matcher(line).find());
        if (experience == null && beginner == null) {
            experience = first(lines, line -> ASKS.matcher(line).find());
            if (experience == null) experience = first(lines, line -> BACKGROUND.matcher(line).find() && !ABOUT_AI.matcher(line).find());
        }
        Integer years = null;
        if (experience != null) {
            var found = YEARS.matcher(experience);
            if (WORK.matcher(experience).find() && found.find() && !NOT_WORK.matcher(experience).find()) years = Integer.valueOf(found.group(1));
        }

        String language = dialect(title);
        if (language == null) language = dialect(text.length() > 1500 ? text.substring(0, 1500) : text);
        if (language == null) {
            var others = languages.stream().filter(name -> !name.equalsIgnoreCase("English")).toList();
            if (!others.isEmpty() && others.size() < 4) language = String.join(", ", others);
        }
        String name = language == null ? null : language.contains("Arabic") ? "Arabic" : language.split(",")[0];
        String fluent = name == null ? null : first(lines, line -> line.contains(name) && FLUENT.matcher(line).find());

        // A language counts when the title or a sentence asks for it. The website's own list has mistakes.
        if (language != null && fluent == null && !title.contains(name) && !language.contains("Arabic")) language = null;

        String once = ONCE.matcher(title).find() || ONCE_TITLE.matcher(title).find() && !title.toLowerCase().contains("interviewer") ? title : first(lines, line -> ONCE.matcher(line).find() && !line.toLowerCase().contains("ai interview"));
        return new Facts(pay == null ? null : pay.min(), pay == null ? null : pay.max(), pay == null ? null : "USD", unit,
                paidPerTask, rates.isEmpty() ? note(payNote) : payNote, !rates.isEmpty(), note(place), years, beginner != null && years == null,
                note(experience != null ? experience : beginner), note(first(lines, line -> NOT_FOR.matcher(line).find())), degree, language, note(fluent), weeklyHours,
                once != null && lines.stream().noneMatch(line -> ONGOING.matcher(line).find()),
                link != null && SIGN_UP.matcher(link).find());
    }

    static List<String> sentences(String text) {
        var lines = new ArrayList<String>();
        for (String line : text.split("\\R|(?<=[a-z0-9)%][.!?])\\s+(?=[A-Z\"“])")) {
            String clean = line.replaceAll("[#*_`>]+|^\\s*[-•·–]\\s*|\\[([^]]*)]\\([^)]*\\)", "$1").replaceAll("\\s+", " ").strip();
            if (clean.length() > 5) lines.add(clean);
        }
        return lines;
    }

    private static String first(List<String> lines, java.util.function.Predicate<String> test) {
        return lines.stream().filter(test).findFirst().orElse(null);
    }

    private static Pay amount(String line) {
        Matcher found = AMOUNT.matcher(line);
        if (!found.find()) return null;
        var min = number(found.group(1), found.group(2));
        var max = found.group(3) == null ? min : number(found.group(3), found.group(4));
        if (max.signum() == 0) return null;
        return max.compareTo(min) < 0 ? new Pay(min, min, null) : new Pay(min, max, null);
    }

    private static BigDecimal number(String digits, String thousand) {
        var value = new BigDecimal(digits.replace(",", ""));
        return thousand == null ? value : value.multiply(BigDecimal.valueOf(1000));
    }

    private static String unitOf(String line) {
        if (PER_TASK.matcher(line).find() || line.matches("(?i).*\\b(?:every|each) task\\b.*")) return "task";
        if (line.matches("(?i).*(?:/|\\bper |\\ban )\\s?(?:hour|hr)\\b.*|.*(?i:hourly).*")) return "hour";
        if (ONCE.matcher(line).find() || line.matches("(?i).*\\b(?:flat|per project|fixed)\\b.*")) return "project";
        return null;
    }

    private static String dialect(String text) {
        var found = DIALECT.matcher(text);
        if (!found.find()) return null;
        String place = found.group(1) != null ? found.group(1) : found.group(2);
        return (place.startsWith("Levant") ? "Levantine" : DIALECT_OF.getOrDefault(place, place)) + " Arabic";
    }

    private static String note(String line) {
        return line == null || line.length() <= MAX_NOTE ? line : line.substring(0, MAX_NOTE).replaceAll("\\s+\\S*$", "") + "…";
    }
}
