## What
<!-- 한두 줄로 변경 내용 요약 -->

## Why
<!-- 배경, 관련 이슈 번호 (Closes #N 또는 Refs #N) -->

## How tested
<!--
- [ ] 빌드 성공 (로컬 assembleDebug)
- [ ] ktlintCheck / lintDebug 통과
- [ ] 실기기에서 동작 확인 (기기명 / OS 버전)
- [ ] AR 변경이 있다면 Cloud Anchor host/resolve 재검증
- [ ] Firestore 스키마 변경 시 기존 문서 호환성 확인
-->

## Screenshots / Video
<!-- UI 변경이 있다면 스크린샷, AR 변경은 짧은 화면녹화(10초) 권장 -->

## Checklist
- [ ] 비밀 키(`local.properties`, `google-services.json` 등)가 커밋되지 않았는지 확인
- [ ] Firestore 스키마/규칙 변경 시 `firestore.rules`·`storage.rules` 를 이 PR 에 함께 업데이트
- [ ] `README.md` / `docs/*` 중 영향받는 문서를 갱신
