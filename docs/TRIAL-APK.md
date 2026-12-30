# 업무 노트 시험판 v0.5.1
- 기존 앱 `kr.glassnote.app` 및 main/release 자동 업데이트 파일은 변경하지 않는다.
- 시험판은 별도 `kr.glassnote.trial` 앱 ID와 제목 "업무 노트 시험판"을 사용한다. 다른 앱의 프라이빗 DB, 설정, 파일을 가져오지 않는다. 카메라 공급자 URI, 작업 그룹, 바로가기, 알림 액션도 분리한다.
- 시험판에는 자동 업데이트 서비스·수신기, 설치 권한, 기존 GitHub 피드 연결이 없다. 드라이브 연결 및 자동 동기화는 꺼져 있으며, HWPX 저장은 사용자가 파일 위치를 선택한다. 저장 파일 이름에는 "시험판-"을 붙인다. 기본 할 일 알림은 꺼짐으로 설정한다.
- 개발 브랜치의 파일을 복제·변환하는 scripts/prepare_trial.py를 사용한다. 시험판 전용 키는 GitHub에 올리지 않고 개발 소스 밖에 보관한다. 원래 앱의 서명 키를 대체할 수 없다.
- 빌드: Android SDK 36의 ANDROID_JAR, BUILD_TOOLS, 별도 PKCS12의 TRIAL_KEYSTORE, 환경변수 TRIAL_KEYSTORE_PASS를 지정하고 `bash scripts/build_trial.sh build/trial-new`. 출력 경로는 매번 새 디렉터리여야 한다. 서명 키 별칭은 glass-note-trial. 빌드 스크립트는 release/에 쓰지 않는다.
- 테스트: `python3 test/TrialIsolationTest.py build/trial-new`; 패키지/authority/affinity/shortcut, 업데이트 비활성, Drive 격리, 앱 이름, OCR 자산 검증.
- 2026-12-30: 전체 SDK36 빌드, 정렬 및 v3 서명 검증, 시험판 분류·저장 78개, 격리 6개, HWPX 7개, OCR→HWPX 9개, 병합 HWPX 10개씩 3회(좌표·OCR·회전 OCR) 통과. 원본과 동일한 OCR/HWPX 자산 바이트 및 ZIP CRC 검사. 실제 휴대폰 설치와 글라스 촬영은 아직 시험하지 않았다.
- 비공개 전달 APK: glass-note-trial-0.5.1.apk (10,086,173 bytes), SHA256 bb03ead605b2074b610c4afd6a4e8d94e6c7f3fd5890d99afe6922df1fd6b614.
- 시험판 서명 인증서 SHA256 5ad034a012bb8f5a21c8b6c42998ad40fcd000b50798270f40b7e7436f3159a1. 기존 v0.4.0 서명 인증서와 다름. 실제 앱을 지우거나 업데이트하지 않는다.
- 실기 시험: 기존 아이콘 유지 → 시험판 설치/실행 → 가상 공문 촬영 → OCR 제목/표/합쳐진 셀/빈 칸 확인 → HWPX 저장 후 파일에서 열기 → 기존 앱의 기록이 그대로인지 확인. 실제 학생 정보는 시험에 사용하지 않는다. 보안 차단을 우회하지 않는다.

## v0.5.2 (실기 저장 오류 수정)
- 같은 독립 패키지 `kr.glassnote.trial`, 동일 시험판 인증서, versionCode 7. 기존 시험판을 삭제하지 않고 덮어 설치하는 후보로 빌드했다. 실제 덮어 설치와 보존은 재시험 대기.
- 0.5.1 실기에서 발생한 Android XML 파서 기능 불일치와 스냅샷 NodeList 처리 문제를 재현·수정. 안드로이드 17 AOSP DOM 구현의 호스트 시험, 가상 양식 및 사용자 제공 사진 축소본의 표 구조(8x3) 검증 완료. 실제 폰에서 HWPX 저장 재시험 필요.
- 비공개 전달 APK: glass-note-trial-0.5.2.apk (10,094,365 bytes), SHA256 9fceacb69b36afdc5f67e25f2cbba4aececeb7d8fc5c1844557bc434f59ea347.
- 사진이나 기록이 이미 있다면 "양식 다시 인식" 후 "한글 HWPX로 저장". 원본 앱·정식 릴리스·실제 사용자 기록에는 변경을 가하지 않았다.

## v0.5.3
- 독립 앱 kr.glassnote.trial, versionCode 8, 동일 시험판 인증서. 복합 업무분장표 4열·세로 병합과 밀집 표 스타일 개선. 실제 기기 재시험 대기.
- 비공개 APK glass-note-trial-0.5.3.apk 10,094,365 bytes, SHA256 e89a0197057aca00cc704dedf52b8f8168a3513dc45beb8d98e7027e5e306fd2.
- 기존 앱·자동 업데이트·release/는 변경하지 않았다.
