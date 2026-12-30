# 업무 노트: 스캔 양식 문서화 (개발 후보)
- 사용자가 요청한 범위: 사진 촬영 시 글자뿐 아니라 제목, 문단, 표와 빈 칸을 보존하는 편집 가능한 문서.
- 기존 0.4.0의 폰 내부 OCR, 저장 및 학생 정보 보호 유지. 원본 사진은 보존, 외부 AI/API 전송 없음.
- 접근: 기존 OCR의 검출 좌표·각도·인식 확률을 함께 보존한다. 텍스트의 상대 위치를 정규화하고 실제 선으로 확인된 표만 셀 구조로 만들며, 불확실한 구역은 수정/확인 대상으로 표시한다. 이전 버전 기록은 재스캔 또는 텍스트 내보내기 가능.
- 내보내기 형식은 사용자 선택 HWPX로 확정; 복잡한 병합표·직인·손글씨·휜 사진을 완벽 복원한다고 주장하지 않는다. 출력 전에 미리보기/교정 지원. 문서 저장 위치는 사용자 직접 선택.
- 단계 1: 독립 구조 인식 모듈, OCR 원본 결과/기존 순수 텍스트 호환, 합성 양식 테스트.
- 단계 2: 사진·구조·수정 내용 저장, 미리보기 및 선택한 포맷 내보내기. 서명 키와 Android 빌드 환경 확인.
- 단계 3: 실제 글라스·폰 촬영, 일반/표 양식과 접힌·펼친 화면, 기존 데이터 유지, APK 크기/서명/업데이트 검사. 사용자 확인 전 main 및 자동 업데이트 파일 변경 금지.
- 기존 v0.4.0 가상 시험 보고서의 업데이트 2개 실패(HTTP 503) 별도 관리.

## 시험 실행
```sh
node --test test/LayoutTest.cjs
python - <<'PYCODE'
from PIL import Image
from pathlib import Path
Path('build').mkdir(exist_ok=True)
for file, name in [('ci/doc.jpg','letter'),('test/fixtures/form-basic.png','form'),('test/fixtures/form-merged.png','merged-form'),('test/fixtures/form-perspective.png','perspective-form'),('test/fixtures/form-dense.png','dense-form')]:
    im=Image.open(file).convert('RGBA')
    Path('build/'+name+'.rgba').write_bytes(im.tobytes())
    if name in ('form','merged-form'):
        Path('build/'+name+'-tilted.rgba').write_bytes(im.rotate(2.3,resample=Image.Resampling.BICUBIC,fillcolor='white').tobytes())
PYCODE
node test/OcrFormTest.cjs
```
JDK로 HwpxWriterTest.java 및 FormDocumentTest.java를 실행한다. FormDocumentTest에는 호스트용 org.json 구현이 필요하며, 앱은 Android의 기본 org.json을 사용한다. 결과 HWPX는 ZIP/XML 구조 검증과 별개로 실제 한컴오피스 열기·편집 시험이 필요하다. 0.5.0 후보의 release/latest.txt 및 기존 서명 APK는 변경하지 않는다.

## 2026-12-30 시험 결과
- 기존 원본: main 5421036, v0.4.0 APK SHA256 aa69eb0869775e5750e0b1c7571f5536311223e071b8a54c10e25eaf681f1408. 변경 없음.
- Android 36 SDK/build-tools 공식 배포본 체크섬 검증, 전체 소스 및 리소스 빌드, D8/zipalign/manifest 검사 성공. v0.5.0 미서명 후보 약 9.7 MiB. 기존 서명 키 없으므로 설치·자동 업데이트 미검증 및 미배포.
- 기존 Java 분류/저장 78개, 업데이트 피드 6개, HWPX 패키징 7개, OCR-HWPX 9개, 구조 5개 및 번들 OCR 모델 3문서(기존 공문, 가상 표, 2.3도 회전한 가상 표) 통과.
- 가상 양식 4행 2열 + 빈 칸, 제목, 본문 내용 복원 확인. HWPX ZIP/XML 검사 성공. 한컴오피스 렌더링/편집과 실제 폰·글라스 촬영, DB 3→4 실제 마이그레이션, 복잡한 병합표·직인·손글씨·원근 왜곡은 아직 검증하지 않음.
- 가상 시험 스크립트는 실패를 기록한 경우 종료코드 1로 반환하도록 보완. 기존 최신 실행 52113552945의 업데이트 시험 2개는 GitHub raw HTTP 503 때문에 실패했음; 원격 배포 상태는 변경하지 않음.

## 0.5.1 병합표 개선 (개발 후보)
- 닫힌 표의 각 가로·세로 구간을 실제 픽셀로 확인한다. 누락된 내부 구간으로 연결된 영역이 직사각형일 때만 병합하고, 일부 끊김·비직사각형·불명확한 선은 글자와 확인 필요 상태를 보존한다. 글자가 경계를 가릴 때는 양쪽의 충분한 빈 구간을 확인하며 검토 표시를 남긴다.
- HWPX는 실제 rowSpan/colSpan과 합산 셀 크기를 사용한다. 덮인 칸에 글자가 있거나 범위가 겹치면 내보내기를 거부한다. 기존 비병합 양식과 빈 칸 유지.
- 구조 시험 8개, 기존 분류/저장 78개, 피드 6개, HWPX 7개, OCR-HWPX 9개, 병합 HWPX 10개씩(합성 좌표, 실제 OCR, 회전한 실제 OCR), OCR 모델 5문서 통과. 가상 4행×4열 표에서 제목 4열 병합, 신청인 2행 병합 및 12개의 실제 셀을 확인했다. 2.3도 회전 이미지도 확인했다.
- Android SDK 36 전체 미서명 빌드 및 zipalign 검사 성공, kr.glassnote.app v0.5.1 code 6. 원본 서명 미확보, 실제 안드로이드 실행 및 업데이트 미검증. 기존 릴리스와 데이터는 변경하지 않았다.
- 실제 공문에 복잡한 중첩표, 희미한 선, 심한 원근 왜곡, 글꼴, 직인 및 손글씨가 포함되면 원본 대조가 필요하다.

## 0.5.2 실기 HWPX 저장·원근 표 개선 (시험판)
- 0.5.1 실제 폰은 촬영·OCR 성공, 표 0개 및 저장 오류. AOSP DOM의 DocumentBuilderFactoryImpl은 Xerces disallow-doctype-decl 기능을 지원하지 않으므로 기존 코드가 ParserConfigurationException을 발생시키는 조건을 재현했다. AOSP의 NodeList는 스냅샷이므로 제거 후 목록이 자동 갱신되지 않는 문제도 재현했다.
- 수정: 번들 XML만 엄격한 UTF-8로 디코딩하고 DTD/외부 엔티티를 차단한 뒤 표준 namespace-aware DOM 파서를 사용한다. 스냅샷 및 라이브 NodeList 모두 처리하고 style itemCnt를 올바르게 갱신한다. 안드로이드 17 Robolectric android-all의 실제 AOSP DOM 구현을 호스트 JVM에서 동작시켜 생성 및 XML 검증에 성공했다. Android 기기 자체에서의 실행 시험은 남아 있다.
- 저장 실패 시 문서 구조/생성/저장 위치를 실제 오류 단계로 구분하고 문서 내용·경로를 진단 로그에 넣지 않는다. ACTION_CREATE_DOCUMENT로 새로 선택한 파일에 표준 쓰기 모드를 사용한다.
- 원근 기울기와 그림자가 있는 사진에서 국소 대비와 교차 선분으로 닫힌 일반 표를 검출한다. 해당 경로는 병합을 추정하지 않으며 원본 대조 표시를 유지한다. 닫히지 않은 별도 표는 글자로 남긴다. 가상 6행×3열 복원과 실제 OCR-HWPX 생성 확인. 사용자 제공 사진의 화면 축소본에서도 첫 8행×3열 표를 확인했으며, 개인 사진/인식문은 개발 저장소에 포함하지 않는다.
- 기존 사진에서 "양식 다시 인식"을 명시적으로 선택하면 재촬영 없이 처리하며, 성공 시 글자와 구조만 갱신하고 원본 사진은 자동 회전하지 않는다. 수동 교정 내용 덮어쓰기 여부를 사용자에게 알린다.
- 호스트 시험: test/AndroidHwpxCompatibilityTest.java, test/PerspectiveFormTest.java. 실제 AOSP DOM 확인은 test/AndroidLibcoreHwpxTest.java를 컴파일한 뒤 classpath에 검증된 Robolectric android-all 17-robolectric-16653203.jar를 지정하여 실행(앱에 포함하지 않음).

## 0.5.3 복합 업무분장표 개선
- 실기 0.5.2: HWPX 저장·열기 성공. 세로 병합 다수의 4열 원본에 대해 부분 2열 표가 추출되고 빠진 열의 글자가 다른 쪽에 나오는 문제 확인.
- 복합 원근표: 긴 내부 세로선과 완전한 바깥 프레임을 먼저 찾고 국소 명암 대비로 행을 검출한다. 각 구간의 선 증거와 OCR 글자 가림을 사용해 직사각형 병합을 구성한다. 불완전한 원근·병합은 반드시 검토 표시를 남긴다. 일반표·직선 병합표 기존 경로와 깨진 표 거부 시험을 유지한다.
- 16행×4열 가상 업무분장표에서 세로 병합(4,2,5,3행), 54개 편집 셀, 실제 번들 OCR 모델 통과. 사용자 제공 화면의 원본 사진 축소본에서도 16×4 및 4개 병합 영역 검증(AOSP DOM으로 HWPX 생성). 사용자 화면/개인 이름 및 기록은 저장소에 넣지 않는다.
- 10행 이상, 4열 이상 표의 HWPX는 전체 인쇄 가능 너비, 8pt 글자, 130% 줄 간격, 왼쪽 정렬, 작은 셀 여백을 사용한다. 나뉘는 경우 첫 행을 반복한다. 일반표는 본문 왼쪽 정렬을 적용한다. 손글씨 또는 기호 위주의 약한 인식 결과가 제목으로 과도하게 확대되지 않도록 제목 판정을 보수화한다.
- 검증: layout 10개, 번들 OCR 7문서, dense HWPX 6개, 기존 HWPX 7개, OCR-HWPX 9개, 병합 10개, Android 호스트 호환 6개, AOSP 실제 DOM 호스트 검증, 시험판 격리 6개, 분류·저장 78개. 실제 0.5.3 휴대폰에서 업데이트·원본 재인식·저장·페이지 확인은 대기.
