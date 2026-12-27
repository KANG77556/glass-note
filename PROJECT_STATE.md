# 업무 노트 (2026-12-27, v0.4.0)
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
- 가상 폰 점검(Android 15, 폴드8 화면 크기, 가짜 음성 인식) 전체 통과: 0.2.0 기록 유지, 문서 읽기, 폰 카메라, 저장, 분류, 목록, 폰 파일 저장, 측면 버튼, 빠른 설정, 큰 글자, 펼친 화면
- 0.2.0에서 고침: 폰 안 인식기에 한국어가 없을 때 기본 인식기로 넘어감(일주일 기억)
- 미검증(실제 기기 필요): 알림 소리가 글라스로 들리는지, 폰 재시작 뒤 알림, 진짜 음성 인식, 글라스 마이크와 소리, 글라스 카메라 촬영, 글라스 버튼 사진 도착, 실제 종이 문서 정확도, 구글 드라이브 파일 계속 쓰기, 글라스 음성 열기
- 0.2.0 추가: 자동 업데이트(glass-note 저장소 main의 release/latest.txt), 가상 폰 시험(device-test 브랜치에 올리면 실행)
- 0.3.0 추가: 문서 찍기(DocActivity). 글라스 카메라 → 안 되면 글라스 버튼 사진 도착을 기다림 → 폰 카메라, 사진 고르기
  - Reader: 보이지 않는 WebView에서 assets/ocr의 PP-OCRv5를 ONNX Runtime Web으로 실행. 모든 주소를 가로채 폰 밖으로 나가지 않음
  - 기울고 흐린 시험 공문 정확도 98.4%(Tesseract 82.0%), 가상 폰에서 한 장 8~9초. 모델은 ci/shrink.py로 반정밀도로 줄임
  - 기한 찾기(Sorter.deadline), 저절로 돌려 읽기, 학생 정보 문서는 폰에만(Sorter.personal). DB 2판(photo, phone 칸 추가)
  - 0.2.0의 UpdateFeed는 20MB보다 큰 APK를 거부함. 설치 파일을 20MB 아래로 유지할 것
- 0.4.0 추가: 할 일 알림(Reminders). 가장 가까운 시각 하나만 정확한 알람으로 예약. 시각이 있으면 30분 전(10분, 1시간, 끄기 선택), 날짜만 있으면 그날 오전 8시. 통화·방해 금지·듣는 중에는 소리를 내지 않음. DB 3판(told 칸 추가)
- 예정: 실제 기기 결과로 보정
- 배포 순서: device-test에 올려 통과 확인(결과는 device-test-results) → main에 올림(올리는 순간 폰에 배포됨)

## 빌드
bash tools.sh 후 KEYSTORE_PASS=$(cat signing-pass.txt) bash build.sh
signing.p12와 signing-pass.txt는 업데이트에 꼭 필요하며 공개 금지
