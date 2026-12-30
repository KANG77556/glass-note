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
for file, name in [('ci/doc.jpg','letter'),('test/fixtures/form-basic.png','form'),('test/fixtures/form-merged.png','merged-form')]:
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
