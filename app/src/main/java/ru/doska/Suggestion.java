package ru.doska;

import java.util.regex.Pattern;

/** Conservative subject decision. Page numbers alone contain no evidence of a school subject. */
public final class Suggestion {
    private static final Pattern GENERIC = Pattern.compile(
            "(?<![а-яa-z])(?:[cс][тt]?[рp]|д[з3]|[рp][тt]|рабоч[а-я]+|тетрад[а-я]*|рис(?:унок)?|"
            + "уч(?:ебник[ае]?)?|чтение|ответ[а-я]*|вопрос[а-я]*|упр(?:ажн[а-я]*)?|дома|задан[а-я]*|"
            + "самостоятельн[а-я]*|контрольн[а-я]*|доделать|тест|подготовить(?:ся)?|страниц[а-я]*|письменно|"
            + "выполнить|прочитать|по|повторить|пересказать|учить|выучить|правило|сделать|конспект|"
            + "материал|текст[ауе]?|завтра|сегодня|классн[а-я]*|работ[а-я]*|до|после|номера?|пункт[а-я]*|"
            + "послезавтра|заголов[а-я]*|подзаголов[а-я]*|конц[а-я]*|част[а-я]*|начал[а-я]*|листоч[а-я]*|середин[а-я]*|"
            + "января|февраля|марта|апреля|мая|июня|июля|августа|сентября|октября|ноября|декабря|"
            + "пятниц[а-я]*|сред[ауые]|вторник[а-я]*|понедельник[а-я]*|четверг[а-я]*|суббот[а-я]*|воскресень[а-я]*)"
            + "(?![а-яa-z])");
    private static final Pattern HINT = Pattern.compile("[а-яa-zäöüßα-ω]{3,}|[=×÷²³√π]");
    public static boolean hasEvidence(String text) {
        return HINT.matcher(GENERIC.matcher(SchoolFeatures.normalize(text)).replaceAll(" ")).find();
    }
    public static int accept(String text, SubjectNet.Result r) {
        if (r == null || r.best == SubjectNet.OTHER || !hasEvidence(text) || r.matched == 0
                || !(r.score >= 0.70) || !(r.margin >= 0.15)) return SubjectNet.OTHER;
        return r.best;
    }
    /** Optional shortcuts for genuinely ambiguous notes, never for bare page numbers. */
    public static int[] alternatives(String text, SubjectNet.Result r) {
        if (r == null || r.best == SubjectNet.OTHER || r.matched == 0 || !hasEvidence(text)
                || !(r.score >= .24) || accept(text, r) != SubjectNet.OTHER) return new int[0];
        int second = -1;
        for (int i = 0; i < SubjectNet.OTHER; i++) {
            if (i != r.best && (second < 0 || r.logits[i] > r.logits[second])) second = i;
        }
        double score = Math.exp(r.logits[second] - r.logits[r.best]) * r.score;
        return score >= .15 ? new int[]{r.best, second} : new int[]{r.best};
    }
    private Suggestion() {}
}
