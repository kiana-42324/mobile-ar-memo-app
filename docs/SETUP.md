# 빌드 & 실행 가이드

## 0. 필수 준비물
- Android Studio Iguana (2023.2) 이상
- JDK 17 (Android Studio 내장 사용 가능)
- **ARCore 지원 실기기** (에뮬레이터 불가. [지원 기기 목록](https://developers.google.com/ar/devices))

## 1. Firebase 프로젝트 생성
1. https://console.firebase.google.com 에서 새 프로젝트 생성
2. **Android 앱 추가** — 패키지 이름: `com.arnote.app`
3. 생성되는 `google-services.json` 파일을 `app/` 디렉터리에 저장
4. **Firestore Database** 활성화 (리전: `asia-northeast3` 권장)
5. **Authentication** → 로그인 방법 → **익명** 활성화
6. **Storage** 활성화

### Firestore 보안 규칙 적용
`docs/ARCHITECTURE.md` §6 의 규칙을 Firebase Console → Firestore → Rules 에 붙여넣기

## 2. Google Cloud (ARCore Cloud Anchor)
1. Firebase 프로젝트와 동일한 GCP 프로젝트에서
2. **APIs & Services → Library → ARCore API** 활성화
3. ARCore 1.20+ 는 keyless auth 를 기본으로 사용하므로 추가 키 발급 불필요

## 3. Gemini API 키
1. https://aistudio.google.com/app/apikey 에서 API 키 생성
2. 프로젝트 루트의 `local.properties` 에 다음 줄 추가:
   ```
   GEMINI_API_KEY=AIza...
   ```
   (`local.properties.example` 참고)

## 4. 빌드 & 실행
```bash
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```
또는 Android Studio 에서 Run.

## 5. 다중 기기 테스트
1. 기기 A에서 앱 실행 → 위치 권한 허용 → **새 공간** 생성
2. 방 한쪽 벽/테이블에 카메라를 비추고 3–5초간 천천히 움직여 feature points 확보
3. 원하는 지점 탭 → 제목/내용 입력 → 저장
4. 기기 B도 동일 Wi-Fi 환경에서 앱 실행 → 위치상 같은 공간 목록에 표시됨 → 입장
5. 기기 B는 동일한 영역을 스캔 → 잠시 후 기기 A가 남긴 메모 핀이 동일한 물리 좌표에 나타남

## 6. 알려진 제약
- Cloud Anchor host/resolve 는 온라인 필수
- Android 8.0 이하 / ARCore 미지원 기기에서 실행 불가
- 실내 저조도, 반사면(유리/금속)에서 정확도 저하
- 이 MVP 에서는 메모 수정/삭제 UI 미구현 (Repository 에는 구현되어 있음)
