package com.astragram.core.text;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Offline Russian &lt;-&gt; English idiom dictionary. No machine translation is involved: only
 * curated idiom pairs with a short Russian explanation of the meaning.
 */
public final class IdiomTranslator {

    /** One idiom occurrence in a text. */
    public static final class Match {
        public final String phrase;
        public final String translation;
        public final String meaning;
        public final int start;
        public final int end;

        public Match(String phrase, String translation, String meaning, int start, int end) {
            this.phrase = phrase == null ? "" : phrase;
            this.translation = translation == null ? "" : translation;
            this.meaning = meaning == null ? "" : meaning;
            this.start = start;
            this.end = end;
        }
    }

    private static final class Entry {
        final String phrase;
        final String translation;
        final String meaning;
        final String lang;

        Entry(String phrase, String translation, String meaning, String lang) {
            this.phrase = phrase;
            this.translation = translation;
            this.meaning = meaning;
            this.lang = lang;
        }
    }

    private static final Comparator<Entry> BY_LENGTH = new Comparator<Entry>() {
        @Override
        public int compare(Entry a, Entry b) {
            if (a.phrase.length() != b.phrase.length()) {
                return b.phrase.length() - a.phrase.length();
            }
            return a.phrase.compareTo(b.phrase);
        }
    };

    private static final IdiomTranslator BUILTIN = new IdiomTranslator();

    private final List<Entry> all;
    private final List<Entry> russian;
    private final List<Entry> english;

    private IdiomTranslator() {
        List<Entry> ru = new ArrayList<>();
        addRu(ru);
        List<Entry> en = new ArrayList<>();
        addEn(en);
        List<Entry> combined = new ArrayList<>(ru);
        combined.addAll(en);
        Collections.sort(combined, BY_LENGTH);
        Collections.sort(ru, BY_LENGTH);
        Collections.sort(en, BY_LENGTH);
        this.all = Collections.unmodifiableList(combined);
        this.russian = Collections.unmodifiableList(ru);
        this.english = Collections.unmodifiableList(en);
    }

    /** Returns the built-in dictionary. */
    public static IdiomTranslator builtin() {
        return BUILTIN;
    }

    /** Number of known idioms in {@code lang} ({@code "ru"} or {@code "en"}). */
    public int size(String lang) {
        return lang != null && lang.toLowerCase(Locale.ROOT).startsWith("ru")
                ? russian.size() : english.size();
    }

    /**
     * Translates a known idiom between Russian and English. Unknown phrases are returned unchanged
     * (trimmed); {@code targetLang} may be {@code "ru"}, {@code "en"} or {@code "auto"}.
     */
    public String translate(String phrase, String targetLang) {
        if (Strings.isBlank(phrase)) {
            return "";
        }
        String clean = Strings.normalizeSpace(phrase.trim());
        String key = cleanPhrase(clean);
        if (key.isEmpty()) {
            return clean;
        }
        String target = Strings.trimLower(targetLang);
        boolean sourceRu = containsCyrillic(key);
        boolean toRu;
        if (target.startsWith("ru")) {
            toRu = true;
        } else if (target.startsWith("en")) {
            toRu = false;
        } else {
            toRu = !sourceRu;
        }
        if (toRu == sourceRu) {
            return clean;
        }
        List<Entry> lookup = sourceRu ? russian : english;
        for (Entry entry : lookup) {
            if (entry.phrase.equals(key)) {
                String result = entry.translation;
                if (Character.isUpperCase(clean.charAt(0))) {
                    result = capitalize(result);
                }
                return result;
            }
        }
        return clean;
    }

    /** Finds idioms of both languages with offsets. The result is never null. */
    public List<Match> find(String text) {
        if (Strings.isBlank(text)) {
            return Collections.emptyList();
        }
        List<Match> found = new ArrayList<>();
        int i = 0;
        while (i < text.length()) {
            if (i > 0 && isWordChar(text.charAt(i - 1))) {
                i++;
                continue;
            }
            boolean matched = false;
            for (Entry entry : all) {
                int length = entry.phrase.length();
                if (length == 0 || i + length > text.length()) {
                    continue;
                }
                if (!text.regionMatches(true, i, entry.phrase, 0, length)) {
                    continue;
                }
                int end = i + length;
                if (end < text.length() && isWordChar(text.charAt(end))
                        && isWordChar(entry.phrase.charAt(length - 1))) {
                    continue;
                }
                found.add(new Match(entry.phrase, entry.translation, entry.meaning, i, end));
                i = end;
                matched = true;
                break;
            }
            if (!matched) {
                i++;
            }
        }
        return Collections.unmodifiableList(found);
    }

    // ------------------------------------------------------------------ data

    private static void addRu(List<Entry> out) {
        out.add(new Entry("бить баклуши", "to twiddle one's thumbs", "бездельничать", "ru"));
        out.add(new Entry("водить за нос", "to lead someone on", "обманывать", "ru"));
        out.add(new Entry("как две капли воды", "like two peas in a pod", "очень похожи", "ru"));
        out.add(new Entry("ни рыба ни мясо", "neither fish nor fowl", "ничем не примечательный", "ru"));
        out.add(new Entry("сесть в лужу", "to make a fool of oneself", "опозориться", "ru"));
        out.add(new Entry("спустя рукава", "to cut corners", "делать небрежно", "ru"));
        out.add(new Entry("засучив рукава", "to roll up one's sleeves", "делать энергично", "ru"));
        out.add(new Entry("держать язык за зубами", "to keep one's mouth shut", "молчать", "ru"));
        out.add(new Entry("язык без костей", "to have a loose tongue", "говорить лишнее", "ru"));
        out.add(new Entry("тянуть кота за хвост", "to drag one's feet", "медлить", "ru"));
        out.add(new Entry("брать быка за рога", "to take the bull by the horns", "действовать решительно", "ru"));
        out.add(new Entry("когда рак на горе свистнет", "when pigs fly", "никогда", "ru"));
        out.add(new Entry("льёт как из ведра", "it's raining cats and dogs", "сильный ливень", "ru"));
        out.add(new Entry("купить кота в мешке", "to buy a pig in a poke", "приобрести неизвестное", "ru"));
        out.add(new Entry("не в своей тарелке", "to feel out of place", "некомфортно", "ru"));
        out.add(new Entry("делать из мухи слона", "to make a mountain out of a molehill", "преувеличивать", "ru"));
        out.add(new Entry("лучше поздно, чем никогда", "better late than never", "запоздало, но хорошо", "ru"));
        out.add(new Entry("волков бояться — в лес не ходить", "nothing ventured, nothing gained", "без риска нет результата", "ru"));
        out.add(new Entry("один в поле не воин", "one man is no warrior", "нужна поддержка", "ru"));
        out.add(new Entry("семь раз отмерь, один раз отрежь", "measure twice, cut once", "тщательно планировать", "ru"));
        out.add(new Entry("не всё то золото, что блестит", "all that glitters is not gold", "не судить по виду", "ru"));
        out.add(new Entry("терпение и труд всё перетрут", "patience and hard work overcome everything", "старание помогает", "ru"));
        out.add(new Entry("тише едешь — дальше будешь", "slow and steady wins the race", "не спешить", "ru"));
        out.add(new Entry("без труда не выловишь и рыбку из пруда", "no pain, no gain", "нужен труд", "ru"));
        out.add(new Entry("время лечит", "time heals all wounds", "боль со временем проходит", "ru"));
        out.add(new Entry("всему своё время", "there is a time for everything", "не торопить события", "ru"));
        out.add(new Entry("глаза боятся, а руки делают", "the eyes are afraid, but the hands do", "страх проходит в работе", "ru"));
        out.add(new Entry("гора родила мышь", "the mountain brought forth a mouse", "большой эффект оказался пустяком", "ru"));
        out.add(new Entry("и волки сыты, и овцы целы", "the wolves are fed and the sheep are whole", "компромисс", "ru"));
        out.add(new Entry("как об стенку горох", "like water off a duck's back", "не действует", "ru"));
        out.add(new Entry("ломать голову", "to rack one's brains", "напряжённо думать", "ru"));
        out.add(new Entry("на вес золота", "worth its weight in gold", "очень ценно", "ru"));
        out.add(new Entry("ни свет ни заря", "at the crack of dawn", "очень рано", "ru"));
        out.add(new Entry("остаться с носом", "to be left empty-handed", "остаться ни с чем", "ru"));
        out.add(new Entry("подлить масла в огонь", "to add fuel to the fire", "ухудшить ситуацию", "ru"));
        out.add(new Entry("попасть в яблочко", "to hit the bull's-eye", "точно угадать", "ru"));
        out.add(new Entry("прикусить язык", "to bite one's tongue", "вовремя замолчать", "ru"));
        out.add(new Entry("рукой подать", "within arm's reach", "очень близко", "ru"));
        out.add(new Entry("с глазу на глаз", "face to face", "наедине", "ru"));
        out.add(new Entry("слово в слово", "word for word", "дословно", "ru"));
        out.add(new Entry("тёртый калач", "a seasoned old hand", "опытный человек", "ru"));
        out.add(new Entry("уши вянут", "it makes one's ears burn", "стыдно слушать", "ru"));
        out.add(new Entry("хватать звёзды с неба", "to reach for the stars", "добиваться большего", "ru"));
        out.add(new Entry("через час по чайной ложке", "at a snail's pace", "очень медленно", "ru"));
        out.add(new Entry("что посеешь, то и пожнёшь", "you reap what you sow", "последствия своих действий", "ru"));
        out.add(new Entry("чудеса в решете", "strange things", "странные дела", "ru"));
        out.add(new Entry("язык до Киева доведёт", "asking questions gets you far", "не бойся спрашивать", "ru"));
        out.add(new Entry("как сельдей в бочке", "packed like sardines", "очень тесно", "ru"));
        out.add(new Entry("в двух шагах", "a stone's throw away", "совсем близко", "ru"));
        out.add(new Entry("сломя голову", "at breakneck speed", "очень быстро", "ru"));
        out.add(new Entry("не покладая рук", "without rest", "неустанно", "ru"));
        out.add(new Entry("вверх дном", "upside down", "перевернуть", "ru"));
        out.add(new Entry("мастер на все руки", "a jack of all trades", "умелый человек", "ru"));
        out.add(new Entry("хлеб насущный", "daily bread", "самое необходимое", "ru"));
        out.add(new Entry("водой не разольёшь", "thick as thieves", "неразлучные друзья", "ru"));
        out.add(new Entry("медвежья услуга", "a disservice", "помощь во вред", "ru"));
        out.add(new Entry("аппетит приходит во время еды", "appetite comes with eating", "втягиваешься по ходу", "ru"));
        out.add(new Entry("держать ухо востро", "to keep one's ears open", "быть настороже", "ru"));
    }

    private static void addEn(List<Entry> out) {
        out.add(new Entry("break the ice", "растопить лёд", "начать общение", "en"));
        out.add(new Entry("piece of cake", "проще простого", "очень легко", "en"));
        out.add(new Entry("hit the nail on the head", "попасть в точку", "точно сказать", "en"));
        out.add(new Entry("let the cat out of the bag", "раскрыть секрет", "выдать тайну", "en"));
        out.add(new Entry("once in a blue moon", "раз в сто лет", "очень редко", "en"));
        out.add(new Entry("see eye to eye", "найти общий язык", "соглашаться", "en"));
        out.add(new Entry("cost an arm and a leg", "стоить как крыло от самолёта", "очень дорого", "en"));
        out.add(new Entry("under the weather", "неважно себя чувствовать", "болеть", "en"));
        out.add(new Entry("spill the beans", "выдать секрет", "проговориться", "en"));
        out.add(new Entry("beat around the bush", "ходить вокруг да около", "не говорить прямо", "en"));
        out.add(new Entry("bite the bullet", "стиснуть зубы", "стерпеть", "en"));
        out.add(new Entry("call it a day", "на сегодня всё", "закончить работу", "en"));
        out.add(new Entry("cut corners", "халтурить", "делать небрежно", "en"));
        out.add(new Entry("every cloud has a silver lining", "нет худа без добра", "в плохом есть хорошее", "en"));
        out.add(new Entry("get cold feet", "струсить", "передумать в последний момент", "en"));
        out.add(new Entry("go the extra mile", "сделать больше", "приложить усилия", "en"));
        out.add(new Entry("hit the road", "отправиться в путь", "уйти", "en"));
        out.add(new Entry("in hot water", "в затруднительном положении", "в неприятностях", "en"));
        out.add(new Entry("it's raining cats and dogs", "льёт как из ведра", "сильный ливень", "en"));
        out.add(new Entry("kill two birds with one stone", "убить двух зайцев", "сделать два дела сразу", "en"));
        out.add(new Entry("let sleeping dogs lie", "не буди лихо", "не поднимать старые вопросы", "en"));
        out.add(new Entry("miss the boat", "опоздать", "упустить шанс", "en"));
        out.add(new Entry("on the fence", "сомневаться", "не определился", "en"));
        out.add(new Entry("pull someone's leg", "разыгрывать", "шутить", "en"));
        out.add(new Entry("see the light", "прозреть", "понять", "en"));
        out.add(new Entry("speak of the devil", "лёгок на помине", "как раз о нём", "en"));
        out.add(new Entry("the last straw", "последняя капля", "предел терпения", "en"));
        out.add(new Entry("throw in the towel", "сдаться", "признать поражение", "en"));
        out.add(new Entry("time flies", "время летит", "быстро проходит", "en"));
        out.add(new Entry("a blessing in disguise", "скрытое благо", "неочевидная удача", "en"));
        out.add(new Entry("actions speak louder than words", "дела говорят громче слов", "важность поступков", "en"));
        out.add(new Entry("better late than never", "лучше поздно, чем никогда", "запоздало, но хорошо", "en"));
        out.add(new Entry("birds of a feather flock together", "рыбак рыбака видит издалека", "похожие люди вместе", "en"));
        out.add(new Entry("easier said than done", "легче сказать, чем сделать", "сложно выполнить", "en"));
        out.add(new Entry("no pain, no gain", "без труда не выловишь и рыбку из пруда", "нужен труд", "en"));
        out.add(new Entry("the ball is in your court", "твой ход", "теперь твоя очередь", "en"));
        out.add(new Entry("wrap one's head around", "осмыслить", "понять", "en"));
        out.add(new Entry("up in the air", "не решено", "под вопросом", "en"));
        out.add(new Entry("out of the blue", "как снег на голову", "неожиданно", "en"));
        out.add(new Entry("a piece of the pie", "доля", "часть прибыли", "en"));
    }

    // ------------------------------------------------------------------ helpers

    private static String cleanPhrase(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        int start = 0;
        int end = lower.length();
        while (start < end && !isWordChar(lower.charAt(start))) {
            start++;
        }
        while (end > start && !isWordChar(lower.charAt(end - 1))) {
            end--;
        }
        return Strings.normalizeSpace(lower.substring(start, end));
    }

    private static boolean containsCyrillic(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '\u0400' && c <= '\u04ff') {
                return true;
            }
        }
        return false;
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private static String capitalize(String value) {
        if (value.isEmpty()) {
            return value;
        }
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }
}
