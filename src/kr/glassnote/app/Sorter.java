package kr.glassnote.app;

import java.util.Calendar;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 말한 내용을 할 일, 상담, 수업, 메모로 나누고 기한을 찾는다. 안드로이드 없이 시험할 수 있게 순수 자바로 쓴다. */
final class Sorter {
    static final int TODO = 0;
    static final int TALK = 1;
    static final int CLASS = 2;
    static final int MEMO = 3;
    static final int DOC = 4;
    static final String[] NAMES = {"할 일", "상담", "수업", "메모", "문서"};
    /** 말해서 저장할 때 고를 수 있는 분류 수. 문서는 찍어서만 만든다. */
    static final int SPOKEN = 4;

    int kind;
    String text;
    /** 기한. 없으면 0. */
    long due;
    /** 기한에 시각까지 있는지. */
    boolean timed;

    // 앞에 분류 이름을 붙여 말하면 그대로 따른다. "할 일, 시험지 인쇄"
    private static final Pattern NAMED = Pattern.compile(
            "^(할\\s?일|상담|수업|메모)(\\s?기록|\\s?메모)?(은|는|으로|로|에|:|,|\\.)?\\s+(.+)$");
    private static final Pattern COUNSEL = Pattern.compile("상담|면담|고민을|힘들어\\s?(하|함|했)|학생\\s?지도");
    private static final Pattern DUTY = Pattern.compile(
            "(하기|해야|할 것|할것|잊지|맡기|보내기|전화|회신|제출|신청|예약|챙기|준비|확인|사기|내기|쓰기|만들기|가져오기|가져가기|물어보기|정리)");
    private static final Pattern DUTY_END = Pattern.compile(
            "([가-힣]기|해야 ?(함|해|돼|됨|한다|합니다|겠다|지)|할 것|할것|해 ?줘|잊지 ?말 ?(것|자|기|고)?|필요(함|해)?)[.!]?$");
    private static final Pattern LESSON = Pattern.compile(
            "[1-3일이삼]\\s?학년|\\d+\\s?반|진도|\\d+\\s?(쪽|페이지)|단원|수행\\s?평가|수업|차시|숙제");
    private static final Pattern PAST = Pattern.compile(
            "([았었였했갔랐렀됐왔났]((음|다|어|어요|습니다|고)?)[.!]?$)|나감|마침|끝냄|진행함");
    private static final Pattern READ = Pattern.compile(
            "^(오늘|남은|내|지금)?\\s*할\\s?일(이|을|은|좀|들|\\s)*\\s*(읽어|알려|말해|뭐|있어|확인해 줘|확인해줘).{0,8}$");
    private static final Pattern CANCEL = Pattern.compile("^(취소|취소해|취소해 줘|취소해줘|아니야|됐어)[.!]?$");

    /** 저장할 말이 아니라 '할 일 읽어 줘' 같은 부탁인지. */
    static boolean asksToRead(String said) {
        return READ.matcher(said.trim()).matches();
    }

    static boolean cancels(String said) {
        return CANCEL.matcher(said.trim()).matches();
    }

    static Sorter sort(String said, long now) {
        Sorter s = new Sorter();
        s.text = said.trim().replaceAll("\\s+", " ");
        Matcher m = NAMED.matcher(s.text);
        String named = m.matches() ? m.group(1).replace(" ", "") : null;
        // '상담 예약하기', '수업 준비하기'는 이름표가 아니라 내용의 일부다.
        boolean label = named != null && (named.equals("할일") || named.equals("메모") || m.group(2) != null || m.group(3) != null);
        if (label) {
            s.text = m.group(4).trim();
            s.kind = named.equals("할일") ? TODO : named.equals("상담") ? TALK : named.equals("수업") ? CLASS : MEMO;
            // 다른 이름표를 붙였어도 상담 내용이면 밖으로 나가지 않게 한다.
            if (s.kind != TALK && COUNSEL.matcher(s.text).find()) s.kind = TALK;
        } else {
            s.kind = guess(s.text);
        }
        if (s.kind == TODO) s.findDue(now);
        return s;
    }

    /** 학생 정보가 밖으로 나가지 않게 상담을 가장 먼저 본다. */
    static int guess(String t) {
        if (COUNSEL.matcher(t).find()) return TALK;
        boolean past = PAST.matcher(t).find();
        if (!past && DUTY_END.matcher(t).find()) return TODO;
        if (LESSON.matcher(t).find()) return CLASS;
        if (!past && (DUTY.matcher(t).find() || t.contains("까지"))) return TODO;
        return MEMO;
    }

    // ---------- 알림 ----------

    private static final long HOUR = 3_600_000L;

    /**
     * 할 일을 알릴 시각. 시각이 있으면 그 몇 분 전, 날짜만 있으면 그날 오전 8시다.
     * 그때가 이미 지났으면 기한 시각에, 날짜만 있으면 그날 오후 4시에 알린다. 모두 지났으면 0.
     */
    static long remindAt(long due, boolean timed, int lead, long now) {
        long first = timed ? due - lead * 60_000L : due + 8 * HOUR;
        long last = timed ? due : due + 16 * HOUR;
        return first > now ? first : last > now ? last : 0;
    }

    /** 지금 알려야 하는지. 폰이 꺼져 있었으면 기한이 조금 지난 것도 알린다. */
    static boolean remindNow(long due, boolean timed, int lead, long now) {
        long first = timed ? due - lead * 60_000L : due + 8 * HOUR;
        return first <= now && now < due + (timed ? 12 : 24) * HOUR;
    }

    // ---------- 문서 ----------

    private static final Pattern PRIVATE = Pattern.compile(
            "상담\\s?(일지|기록|내용|카드)|생활\\s?기록부|주민등록\\s?번호|명렬표|명단|성적\\s?(표|일람)|진단서");

    /** 학생이나 개인 정보가 들어 있어 보이는 문서. */
    static boolean personal(String doc) {
        return PRIVATE.matcher(doc).find();
    }

    /** 공문이면 '제목' 줄을, 아니면 처음 나오는 제대로 된 줄을 제목으로 쓴다. */
    static String title(String doc) {
        String first = null;
        for (String line : doc.split("\n")) {
            String t = line.trim();
            Matcher m = Pattern.compile("^제\\s?목\\s*[:：]?\\s*(.{2,})$").matcher(t);
            if (m.matches()) return m.group(1).trim();
            if (first == null && t.replaceAll("[^가-힣A-Za-z]", "").length() >= 2) first = t;
        }
        return first == null ? "글자 없는 문서" : first;
    }

    private static final Pattern FULL = Pattern.compile(
            "(20\\d\\d)\\s?[.년/-]\\s?(\\d{1,2})\\s?[.월/-]\\s?(\\d{1,2})|(\\d{1,2})\\s?월\\s?(\\d{1,2})\\s?일");

    /** 문서에서 제출 기한을 찾아 할 일로 만든다. 없거나 이미 지났으면 null. */
    static Sorter deadline(String doc, long now) {
        String[] lines = doc.split("\n");
        for (int pass = 0; pass < 2; pass++) {
            for (String line : lines) {
                boolean strong = Pattern.compile("기한|마감|제출일").matcher(line).find();
                boolean weak = line.contains("까지") && !line.contains("부터") && !line.contains("~");
                if (pass == 0 ? !strong : !weak) continue;
                Matcher m = FULL.matcher(line);
                // '1. 4. ~ 1. 8.'처럼 기간이면 마지막 날이 기한이다.
                String[] found = null;
                int end = 0;
                while (m.find()) {
                    found = new String[]{m.group(1), m.group(2) == null ? m.group(4) : m.group(2), m.group(3) == null ? m.group(5) : m.group(3)};
                    end = m.end();
                }
                if (found == null || !valid(found[1], 12) || !valid(found[2], 31)) continue;
                Sorter s = new Sorter();
                s.kind = TODO;
                // 날짜 뒤에 적힌 시각만 본다.
                s.text = found[1] + "월 " + found[2] + "일 " + line.substring(end).replaceAll("^[.\\s]*(\\([^)]*\\))?", "");
                s.findDue(now);
                if (found[0] != null) {
                    Calendar c = Calendar.getInstance();
                    c.setTimeInMillis(s.due);
                    c.set(Calendar.YEAR, Integer.parseInt(found[0]));
                    s.due = c.getTimeInMillis();
                }
                if ((s.timed ? s.due : s.due + 86_400_000L) <= now) continue;
                s.text = title(doc) + " (제출)";
                return s;
            }
        }
        return null;
    }

    // ---------- 기한 ----------

    private static final String DAYS = "일월화수목금토";
    private static final Pattern DATE = Pattern.compile("(\\d{1,2})\\s?월\\s?(\\d{1,2})\\s?일");
    private static final Pattern AFTER = Pattern.compile("(\\d{1,2})\\s?일\\s?(뒤|후)");
    private static final Pattern DAY = Pattern.compile("(?<![\\d월]\\s?)(?<!\\d)(\\d{1,2})\\s?일(까지|에|날|\\s?(오전|오후))");
    private static final Pattern WEEKDAY = Pattern.compile("(이번\\s?주|다음\\s?주|다다음\\s?주)?\\s?([일월화수목금토])요일");
    private static final Pattern TIME = Pattern.compile("(오전|오후|아침|저녁|밤)?\\s?(\\d{1,2})\\s?시(?!간)\\s?((\\d{1,2})\\s?분|반)?");
    private static final Pattern CLOCK = Pattern.compile("(오전|오후)?\\s?(\\d{1,2}):(\\d{2})");

    private void findDue(long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        clear(c);
        int today = c.get(Calendar.DAY_OF_WEEK) - 1;
        boolean dated = true;
        Matcher m;
        if ((m = DATE.matcher(text)).find() && valid(m.group(1), 12) && valid(m.group(2), 31)) {
            long start = c.getTimeInMillis();
            c.set(Calendar.DAY_OF_MONTH, 1);
            c.set(Calendar.MONTH, Integer.parseInt(m.group(1)) - 1);
            c.set(Calendar.DAY_OF_MONTH, Math.min(Integer.parseInt(m.group(2)), c.getActualMaximum(Calendar.DAY_OF_MONTH)));
            if (c.getTimeInMillis() < start) c.add(Calendar.YEAR, 1);
        } else if ((m = AFTER.matcher(text)).find()) {
            c.add(Calendar.DAY_OF_MONTH, Integer.parseInt(m.group(1)));
        } else if (text.contains("내일모레") || text.contains("모레")) {
            c.add(Calendar.DAY_OF_MONTH, 2);
        } else if (text.contains("글피")) {
            c.add(Calendar.DAY_OF_MONTH, 3);
        } else if (text.contains("내일")) {
            c.add(Calendar.DAY_OF_MONTH, 1);
        } else if (text.contains("오늘")) {
            c.add(Calendar.DAY_OF_MONTH, 0);
        } else if ((m = WEEKDAY.matcher(text)).find()) {
            int want = DAYS.indexOf(m.group(2));
            String week = m.group(1) == null ? "" : m.group(1).replace(" ", "");
            // 한 주는 월요일에 시작한다고 본다.
            int gap = (want + 6) % 7 - (today + 6) % 7;
            if (week.isEmpty()) c.add(Calendar.DAY_OF_MONTH, gap > 0 ? gap : gap + 7);
            else c.add(Calendar.DAY_OF_MONTH, gap + (week.equals("다음주") ? 7 : week.equals("다다음주") ? 14 : 0));
        } else if ((m = DAY.matcher(text)).find() && valid(m.group(1), 31)) {
            int want = Integer.parseInt(m.group(1));
            if (want < c.get(Calendar.DAY_OF_MONTH)) {
                c.set(Calendar.DAY_OF_MONTH, 1);
                c.add(Calendar.MONTH, 1);
            }
            c.set(Calendar.DAY_OF_MONTH, Math.min(want, c.getActualMaximum(Calendar.DAY_OF_MONTH)));
        } else {
            dated = false;
        }

        int hour = -1;
        int minute = 0;
        String half = null;
        if ((m = TIME.matcher(text)).find()) {
            half = m.group(1);
            hour = Integer.parseInt(m.group(2));
            minute = m.group(3) == null ? 0 : m.group(4) == null ? 30 : Integer.parseInt(m.group(4));
        } else if ((m = CLOCK.matcher(text)).find()) {
            half = m.group(1);
            hour = Integer.parseInt(m.group(2));
            minute = Integer.parseInt(m.group(3));
        }
        if (hour >= 0 && hour <= 24 && minute < 60) {
            boolean later = "오후".equals(half) || "저녁".equals(half) || "밤".equals(half);
            if (later && hour < 12) hour += 12;
            else if ("오전".equals(half) && hour == 12) hour = 0;
            else if (half == null && hour >= 1 && hour <= 7) hour += 12; // 학교에서 '4시'는 오후로 본다.
            c.set(Calendar.HOUR_OF_DAY, hour);
            c.set(Calendar.MINUTE, minute);
            // 날짜 없이 이미 지난 시각이면 다음 날로 본다.
            if (!dated && c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_MONTH, 1);
            timed = true;
        }
        if (dated || timed) due = c.getTimeInMillis();
    }

    private static boolean valid(String n, int max) {
        int v = Integer.parseInt(n);
        return v >= 1 && v <= max;
    }

    static void clear(Calendar c) {
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
    }

    /** '오늘 오후 4시', '12월 30일 수요일'처럼 읽기 좋은 기한. */
    static String when(long due, boolean timed, long now) {
        if (due == 0) return "";
        Calendar d = Calendar.getInstance();
        d.setTimeInMillis(due);
        Calendar day = (Calendar) d.clone();
        clear(day);
        Calendar n = Calendar.getInstance();
        n.setTimeInMillis(now);
        clear(n);
        long gap = Math.round((day.getTimeInMillis() - n.getTimeInMillis()) / 86_400_000.0);
        String s = gap == 0 ? "오늘" : gap == 1 ? "내일" : gap == 2 ? "모레"
                : (d.get(Calendar.MONTH) + 1) + "월 " + d.get(Calendar.DAY_OF_MONTH) + "일 "
                + DAYS.charAt(d.get(Calendar.DAY_OF_WEEK) - 1) + "요일";
        if (!timed) return s;
        int h = d.get(Calendar.HOUR_OF_DAY);
        int min = d.get(Calendar.MINUTE);
        return s + (h < 12 ? " 오전 " : " 오후 ") + (h % 12 == 0 ? 12 : h % 12) + "시" + (min == 0 ? "" : " " + min + "분");
    }
}
