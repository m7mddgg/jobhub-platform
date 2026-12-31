package com.jobs.jobhub.assistant;

import com.jobs.jobhub.model.SavedJob.Source;
import com.jobs.jobhub.source.ExternalJob;

import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

// Finds projects for the assistant. The model translates what the visitor said into English search words.
final class JobFinder {
    enum Kind { ANY, FREELANCE, AI_TRAINING }

    private static final String WORD = "\\p{L}\\p{N}";
    private static final Pattern EVERYWHERE = Pattern.compile(
            "(?i)worldwide|\\bglobal\\b|^(anywhere|remote)$|anywhere in the world|\\bemea\\b|\\bmena\\b|middle east");
    // The same rule as ELSEWHERE in find-jobs.ts: some titles name the place, such as "Singer (Europe)".
    private static final Pattern ELSEWHERE = Pattern.compile("\\((?:[^()]*[^()\\w])?(?:U\\.?S\\.?A?|UK|Canada|California|LATAM"
            + "|Europe|France|Germany|Spain|Italy|Asia|India|Australia|South Africa)\\b[^()]*\\)");

    private static final Pattern EXPERIENCED = Pattern.compile("(?i)\\b(senior|sr|lead|principal|staff|head|director|manager|architect"
            + "|owner|expert|professional|attorney|lawyers?|physicians?|doctors?|ph\\.?d|cpa|cfa)\\b");

    // The listing asks for people who already did this work.
    private static final Pattern ASKS_FOR_EXPERTS = Pattern.compile("(?i)\\b(?:experienced|seasoned|senior|experts?|licen[cs]ed|proven|extensive|significant"
            + "|hands-on|professionals?|strong (?:[\\w-]+ ){0,3}(?:background|experience)|who(?:'ve| have) (?:owned|led|built|run|managed|worked|shipped))\\b");

    private JobFinder() {}

    // Websites rarely state a level, but titles and tags such as "Expert" do.
    static boolean experienced(ExternalJob job) {
        var facts = job.facts();
        // "Native Zaza Expert" only asks for the language.
        if (facts != null && facts.beginner() || job.title().startsWith("Native ")) return false;
        if (facts != null && (facts.years() != null || facts.degree() != null || facts.notForNote() != null
                || facts.experienceNote() != null && ASKS_FOR_EXPERTS.matcher(facts.experienceNote()).find())) return true;
        return EXPERIENCED.matcher(job.title() + " | " + (job.facts() != null && job.facts().language() != null ? "" : String.join(" | ", job.tags()))).find();
    }

    static List<ExternalJob> find(List<ExternalJob> jobs, List<String> words, Kind kind, String country,
                                  List<String> languages, boolean beginner, int limit) {
        var patterns = words.stream().map(String::strip).filter(word -> !word.isEmpty()).distinct().limit(10)
                .map(JobFinder::pattern).toList();
        record Found(ExternalJob job, int score, boolean spoken) {}
        // Equal scores keep the order of the page, which mixes the websites.
        var best = jobs.stream().filter(job -> kind == Kind.ANY || (kind == Kind.AI_TRAINING) == (job.source() == Source.AiTrainer))
                .filter(job -> openTo(job, country) && (language(job) == null || speaks(job, languages)))
                .map(job -> new Found(job, patterns.stream().mapToInt(word -> score(job, word)).sum(), language(job) != null))
                .filter(found -> patterns.isEmpty() || found.score() > 0)
                .sorted(Comparator.<Found>comparingInt(found -> beginner && experienced(found.job()) ? 1 : 0)
                        // A job that needs the visitor's own language has far fewer people to compete with.
                        .thenComparing(found -> found.spoken() ? 0 : 1)
                        .thenComparing(Comparator.comparingInt(Found::score).reversed()))
                .limit(limit).map(Found::job).toList();
        // A beginner only sees jobs for experienced people when there is hardly anything else.
        var fitting = best.stream().filter(job -> !experienced(job)).toList();
        return beginner && fitting.size() >= 3 ? fitting : best;
    }

    // Nobody can record Danish conversations without Danish, so such a job needs the language to be named.
    private static String language(ExternalJob job) {
        return job.facts() == null ? null : job.facts().language();
    }

    private static boolean speaks(ExternalJob job, List<String> languages) {
        return languages.stream().anyMatch(name -> !name.isBlank() && language(job).toLowerCase().contains(name.strip().toLowerCase()));
    }

    static boolean openTo(ExternalJob job, String country) {
        if (job.facts() != null && job.facts().placeNote() != null && !job.facts().placeNote().contains(country)) return false;
        String place = job.location();
        if (ELSEWHERE.matcher(job.title()).find() && !job.title().contains(country)) return false;
        return place == null || place.isBlank() || EVERYWHERE.matcher(place).find()
                || Pattern.compile("\\b" + Pattern.quote(country) + "\\b", Pattern.CASE_INSENSITIVE).matcher(place).find();
    }

    private static int score(ExternalJob job, Pattern word) {
        // Remotive adds many loosely related tags.
        String skills = job.source() == Source.Remotive ? "" : String.join(" | ", job.tags());
        return (word.matcher(job.title()).find() ? 5 : 0)
                + (word.matcher(skills + " | " + job.category() + " | " + job.company()).find() ? 3 : 0)
                + (job.description() != null && word.matcher(job.description()).find() ? 1 : 0);
    }

    // Whole words, so "java" does not find "javascript".
    private static Pattern pattern(String word) {
        return Pattern.compile("(?<![" + WORD + "])" + Pattern.quote(word) + "(?:s|js|\\.js|ers?|ing)?(?![" + WORD + "+#])",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}
