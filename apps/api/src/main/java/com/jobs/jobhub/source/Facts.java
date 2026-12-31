package com.jobs.jobhub.source;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;

// What a listing really says, read from its full text. Every "...Note" is a sentence of the listing itself, because a
// summary can change the meaning. Anything unknown is left out.
@JsonInclude(JsonInclude.Include.NON_DEFAULT)
public record Facts(
        // The pay as numbers and what they are for: hour, recorded_hour, task, project, week, month or year.
        BigDecimal payMin, BigDecimal payMax, String currency, String payUnit,
        // True when the money is paid for each accepted task and the hourly number is only an estimate.
        boolean paidPerTask, String payNote,
        // The rate depends on where you live. The note then has the rates that the listing names.
        boolean payByPlace,
        // Set when people outside this place cannot take part, although the website lists the job more widely.
        String placeNote,
        // What the listing asks for, and who it says it does not suit.
        Integer years, boolean beginner, String experienceNote, String notForNote, String degree,
        String language, String languageNote, String weeklyHours,
        // One interview, study or recording instead of ongoing work.
        boolean once,
        // The Apply link opens a general registration page, not this job.
        boolean signUp) {

    static Facts ofPay(BigDecimal min, BigDecimal max, String currency, String unit) {
        return new Facts(min, max, currency, unit, false, null, false, null, null, false, null, null, null, null, null, null, false, false);
    }

    // For example "$60-120/hr" or "$7 per recorded hour".
    String payText() {
        if (payMax == null) return null;
        String sign = "USD".equals(currency) ? "$" : "";
        String amount = payMin == null ? "Up to " + sign + plain(payMax) : payMin.compareTo(payMax) == 0 ? sign + plain(payMax)
                : sign + plain(payMin) + "-" + plain(payMax);
        if (sign.isEmpty() && currency != null) amount += " " + currency;
        return amount + switch (payUnit == null ? "" : payUnit) {
            case "" -> "";
            case "hour" -> "/hr";
            case "recorded_hour" -> " per recorded hour";
            case "project" -> " for the project";
            default -> " per " + payUnit;
        };
    }

    private static String plain(BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString();
    }
}
