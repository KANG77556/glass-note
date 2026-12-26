# 업무 노트 (2026-12-26, v0.2.0)
목적: 젠틀몬스터 글라스 + 갤럭시 폴드8에서 음성 업무 메모와 문서 촬영 정리

## 정한 것
- 글라스 AI와 따로 만드는 새 앱. 디자인은 시안 1안(큰 버튼 두 개)
- 폰 + 구글 드라이브 저장. 상담은 폰에만(제안대로 적용, 사용자가 바꿀 수 있음)

## 구조
- MainActivity 첫 화면 / SpeakActivity 말하기 창(잠금 화면에서도 열림) / NotesActivity 목록 / SettingsActivity 설정
- Sorter: 분류와 기한 찾기(순수 자바, test/SorterTest) / Notes: SQLite / DriveFile: 고른 파일 하나를 통째로 다시 씀
- Ear, Speaker, Ui, QuickTile, GlassActivity: 글라스 AI 0.8.0에서 가져와 고침. Ear는 폰 안 인식을 먼저 쓰고 안 되면 기본 인식

## 상태
- 완료: 빌드, 서명, 분류와 저장 형식 시험 56개, 업데이트 파일 시험 6개
- 미검증(기기에서 한 번도 실행하지 않음): 화면 모양, 음성 인식, 글라스 마이크, 드라이브 파일 계속 쓰기, 측면 버튼, 빠른 설정, 글라스 음성 열기
- 0.2.0 추가: 자동 업데이트(glass-note 저장소 main의 release/latest.txt), 가상 폰 시험(device-test 브랜치에 올리면 실행)
- 예정: 문서 찍기(글자 추출), 할 일 알림
- GitHub: 올리기 승인됨. KANG77556/glass-note 저장소가 만들어지기를 기다림. device-test 통과 뒤 main에 올림

## 빌드
bash tools.sh 후 KEYSTORE_PASS=$(cat signing-pass.txt) bash build.sh
signing.p12와 signing-pass.txt는 업데이트에 꼭 필요하며 공개 금지
