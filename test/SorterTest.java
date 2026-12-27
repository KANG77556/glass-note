package kr.glassnote.app;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public final class SorterTest {
    private static int bad;
    private static int all;
    private static long now;

    private static void same(String what, Object got, Object want) {
        all++;
        if (String.valueOf(got).equals(String.valueOf(want))) return;
        bad++;
        System.out.println("실패 " + what + ": " + got + " / 기대 " + want);
    }

    private static void kind(String said, int want) {
        same(said, Sorter.NAMES[Sorter.sort(said, now).kind], Sorter.NAMES[want]);
    }

    private static void due(String said, String want) {
        Sorter s = Sorter.sort(said, now);
        same(said, s.due == 0 ? "" : String.format("%1$tm-%1$td %1$tH:%1$tM", s.due) + (s.timed ? "" : " 종일"), want);
    }

    private static void docDue(String doc, String want) {
        Sorter s = Sorter.deadline(doc, now);
        same("문서 기한 " + doc.substring(doc.lastIndexOf('\n') + 1), s == null ? ""
                : String.format("%1$ty-%1$tm-%1$td %1$tH:%1$tM", s.due) + (s.timed ? "" : " 종일"), want);
    }

    public static void main(String[] a) {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Seoul"));
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.DECEMBER, 28, 9, 30, 0); // 월요일
        now = c.getTimeInMillis();
        kind("내일 3교시 전까지 시험지 인쇄 맡기기", Sorter.TODO);
        kind("학부모 회신 전화하기", Sorter.TODO);
        kind("2학년 3반 수행평가지 인쇄하기", Sorter.TODO);
        kind("수업 준비하기", Sorter.TODO);
        kind("공문 제출 금요일까지", Sorter.TODO);
        kind("교장 선생님께 보고해야 함", Sorter.TODO);
        kind("우유 사 오는 거 잊지 말기", Sorter.TODO);
        kind("할 일 프린터 토너", Sorter.TODO);
        kind("할일, 프린터 토너", Sorter.TODO);
        kind("2학년 3반 교과서 84쪽까지 나갔음", Sorter.CLASS);
        kind("1학년 2반 진도 3단원까지", Sorter.CLASS);
        kind("오늘 3반은 숙제를 절반이 안 해 왔다", Sorter.CLASS);
        kind("수업 기록 2단원 토론 반응이 좋았음", Sorter.CLASS);
        kind("진로 상담 다음 주 다시 만나기", Sorter.TALK);
        kind("내일 학생 상담 예약하기", Sorter.TALK);
        kind("할 일 내일 김 학생 상담하기", Sorter.TALK);
        kind("메모 학부모 면담 내용 정리", Sorter.TALK);
        kind("요즘 많이 힘들어하는 학생이 있음", Sorter.TALK);
        kind("복도 게시판 색이 마음에 든다", Sorter.MEMO);
        kind("메모 회의실 비밀번호 바뀜", Sorter.MEMO);
        kind("보고서 제출했음", Sorter.MEMO);
        same("이름표 떼기", Sorter.sort("할 일 프린터 토너", now).text, "프린터 토너");
        same("이름표 아님", Sorter.sort("수업 준비하기", now).text, "수업 준비하기");
        same("상담 이름표", Sorter.sort("상담 기록 진로 고민", now).text, "진로 고민");
        due("오늘 4시까지 공문 회신하기", "12-28 16:00");
        due("내일 오전 10시 반까지 자료 보내기", "12-29 10:30");
        due("내일 공문 보내기", "12-29 00:00 종일");
        due("모레 전화하기", "12-30 00:00 종일");
        due("내일모레 전화하기", "12-30 00:00 종일");
        due("금요일까지 공문 제출하기", "01-01 00:00 종일");
        due("월요일까지 공문 제출하기", "01-04 00:00 종일");
        due("다음 주 수요일까지 제출하기", "01-06 00:00 종일");
        due("이번 주 목요일 3시까지 제출하기", "12-31 15:00");
        due("1월 5일까지 제출하기", "01-05 00:00 종일");
        due("12월 30일 오후 2시 30분까지 제출하기", "12-30 14:30");
        due("30일까지 제출하기", "12-30 00:00 종일");
        due("5일까지 제출하기", "01-05 00:00 종일");
        due("3일 뒤 확인하기", "12-31 00:00 종일");
        due("8시까지 문 잠그기", "12-29 08:00");
        due("오후 5:20 버스 타기", "12-28 17:20");
        due("3교시 전 시험지 맡기기", "");
        due("2시간 자료 정리하기", "");
        due("2월 31일까지 정리하기", "02-28 00:00 종일");
        due("프린터 토너 사기", "");
        same("읽기", Sorter.asksToRead("할 일 읽어 줘"), true);
        same("읽기", Sorter.asksToRead("오늘 할 일이 뭐야"), true);
        same("읽기", Sorter.asksToRead("남은 할 일 알려줘"), true);
        same("읽기 아님", Sorter.asksToRead("할 일 프린터 토너 사기"), false);
        same("읽기 아님", Sorter.asksToRead("학생들에게 할 일을 정리해서 알려 주기"), false);
        same("취소", Sorter.cancels("취소"), true);
        same("취소 아님", Sorter.cancels("예약 취소하기"), false);
        same("때", Sorter.when(now, true, now), "오늘 오전 9시 30분");
        same("때", Sorter.when(now + 4 * 86_400_000L, false, now), "1월 1일 금요일");

        String doc = "밀성제일고등학교\n수신 각 부서\n제목 겨울방학 일정 안내\n가.방학 기간:2026.12.31.(목)~2027.2.1.(월)\n나.오전9시부터 12시30분까지\n";
        same("문서 제목", Sorter.title(doc), "겨울방학 일정 안내");
        same("제목 줄 없음", Sorter.title("- 1 -\n가정통신문\n내용"), "가정통신문");
        same("기한 없음", Sorter.deadline(doc, now) == null, true);
        docDue(doc + "라.제출 기한:2026년 12월 30일(수)오후 4시까지", "26-12-30 16:00");
        docDue(doc + "제출기한: 2027. 1. 5.(화) 17:00", "27-01-05 17:00");
        docDue(doc + "신청 마감 2027.1.8.", "27-01-08 00:00 종일");
        docDue(doc + "접수 기한: 2027. 1. 4.(월) ~ 2027. 1. 8.(금)", "27-01-08 00:00 종일");
        docDue(doc + "1월 6일까지 회신 바랍니다", "27-01-06 00:00 종일");
        docDue(doc + "제출 기한: 2026. 12. 1.까지", "");
        same("개인 정보 문서", Sorter.personal("2학년 3반 명렬표"), true);
        same("일반 문서", Sorter.personal(doc), false);
        long h = 3_600_000L;
        same("30분 전", Sorter.remindAt(now + h, true, 30, now), now + h / 2);
        same("30분이 안 남으면 기한에", Sorter.remindAt(now + h / 4, true, 30, now), now + h / 4);
        same("지난 기한", Sorter.remindAt(now - 1, true, 30, now), 0L);
        long day = now - 9 * h - h / 2; // 오늘 0시
        same("내일은 오전 8시", Sorter.remindAt(day + 24 * h, false, 30, now), day + 32 * h);
        same("오늘 8시가 지났으면 오후 4시", Sorter.remindAt(day, false, 30, now), day + 16 * h);
        same("아직 이름", Sorter.remindNow(now + h, true, 30, now), false);
        same("알릴 때", Sorter.remindNow(now + h / 2, true, 30, now), true);
        same("꺼진 사이 지난 것", Sorter.remindNow(now - 2 * h, true, 30, now), true);
        same("너무 지난 것", Sorter.remindNow(now - 13 * h, true, 30, now), false);
        same("오래된 날짜", Sorter.remindNow(day - 24 * h, false, 30, now), false);

        List<Notes.Note> list = new ArrayList<>();
        for (String t : new String[]{"내일 공문 보내기", "진로 상담 비밀 내용", "2학년 3반 진도 84쪽"}) {
            Sorter s = Sorter.sort(t, now);
            Notes.Note n = new Notes.Note();
            n.kind = s.kind;
            n.text = s.text;
            n.due = s.due;
            n.made = now;
            list.add(n);
        }
        Notes.Note d = new Notes.Note();
        d.kind = Sorter.DOC;
        d.text = doc;
        d.made = now;
        list.add(d);
        Notes.Note hidden = new Notes.Note();
        hidden.kind = Sorter.DOC;
        hidden.text = "학생 명단 비밀";
        hidden.phoneOnly = true;
        list.add(hidden);
        String page = DriveFile.page(list, now);
        same("드라이브에 상담 없음", page.contains("비밀"), false);
        same("드라이브에 할 일", page.contains("[ ] 내일 공문 보내기  (기한 2026-12-29)"), true);
        same("드라이브에 수업", page.contains("[수업]\r\n2학년 3반 진도 84쪽"), true);
        same("드라이브에 문서", page.contains("[문서]\r\n■ 겨울방학 일정 안내"), true);
        System.out.println(bad == 0 ? "분류와 저장 시험 " + all + "개 통과" : bad + "개 실패 / " + all);
        if (bad > 0) System.exit(1);
    }
}
