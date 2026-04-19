# ARNote — 다중 사용자 협업 AR 공간 메모

같은 공간(현장·사무실·창고)에서 여러 사용자가 카메라로 본 3D 좌표에 메모를 남기고,
다른 팀원의 기기에 실시간으로 동기화되는 Android 협업 앱 프로토타입.

> 팀원이라면 — 이 README 의 **시작하기** 섹션만 따라가도 30분 안에 빌드가 됩니다.
> 아키텍처 깊이 들어가려면 [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md),
> 협업 워크플로는 [`CONTRIBUTING.md`](CONTRIBUTING.md) 를 보세요.

---

## 핵심 가치

| 요구 | 구현 |
|---|---|
| 실내 위치 공유 (평균 ~15 cm) | ARCore **Persistent Cloud Anchor** (1년 TTL) |
| 메모 실시간 동기화 (≤ 2초) | Firestore SnapshotListener (실측 < 1초) |
| 현장 사진 자동 설명 | Google **Gemini Vision** (모델 폴백 체인) |
| GPS 기반 공간 추천 | `FusedLocationProvider` + 클라이언트 거리 정렬 |

## 기술 스택

Android (minSdk 24 / target 34) · Kotlin 1.9 · Jetpack Compose + Material 3 · Coroutines + Flow ·
Hilt · ARCore 1.41 + SceneView 2.1.1 · Firebase (Auth / Firestore / Storage) · Gemini Vision REST.

---

## 시작하기

> **소요 시간: 약 30분** (Firebase / GCP 처음 셋업 시)

### 0. 사전 준비

- Android Studio Hedgehog (2023.1) 이상 / JDK 17
- ARCore 지원 안드로이드 실기기 (에뮬레이터로는 AR 동작 검증 불가) — [지원 기기 목록](https://developers.google.com/ar/devices)
- Google 계정 (Firebase + GCP + Gemini 모두 동일 계정 권장)

### 1. 저장소 받기

```bash
git clone <repo-url> mobile_ar_memo_app
cd mobile_ar_memo_app
```

### 2. `local.properties` 만들기

```bash
cp local.properties.example local.properties
```

편집기로 열어 두 줄을 채웁니다.

- `sdk.dir` — Android Studio가 처음 빌드할 때 자동으로 채워주는 경우가 많음
- `GEMINI_API_KEY` — 본인 키를 [aistudio.google.com/apikey](https://aistudio.google.com/apikey) 에서 발급해 입력

> 팀 키를 공유하지 마세요. 무료 할당량이 사람 수만큼 나뉘고, 키 유출 시 회수가 골치 아파집니다.

### 3. Firebase 연결 (`google-services.json` 받기)

1. 팀 관리자에게 본인 Google 계정을 Firebase 콘솔의 **Editor / Viewer** 로 추가해 달라고 요청
2. Firebase Console 접속 → 본 프로젝트 → 톱니바퀴 → **프로젝트 설정** → "내 앱" 섹션
3. Android 앱 (`com.arnote.app`) 의 `google-services.json` 다운로드
4. 다운로드한 파일을 **`app/google-services.json`** 경로에 저장 (gitignore 됨)

### 4. ARCore Cloud Anchor 사용 권한 (GCP)

1. 같은 Google 계정이 이 프로젝트의 **GCP IAM** 에 추가되어 있어야 함 (관리자에게 요청)
2. 본인 디버그 키스토어의 SHA-1 지문을 확인:

   ```bash
   keytool -list -v -keystore ~/.android/debug.keystore \
     -alias androiddebugkey -storepass android -keypass android
   ```

3. 위 SHA-1 을 GCP Console → **APIs & Services → Credentials → OAuth 2.0 Client (Android)** 에 추가 (관리자에게 한 번만 요청하면 됩니다)
4. ARCore Cloud Anchor API 가 **Enabled** 인지 확인 (한 번 켜져 있으면 모든 팀원이 공유)

### 5. 빌드 + 실행

```bash
./gradlew assembleDebug
```

또는 Android Studio 에서 ▶︎ Run. 실기기를 USB 디버깅으로 연결한 상태여야 합니다.

### 6. 동작 확인 체크리스트

- 앱 시작 → 위치 권한 허용 → 공간 목록 → "새 공간" 으로 현재 위치 등록
- 공간 진입 → 카메라가 켜지고 평면이 인식되는지 (몇 초 천천히 둘러보기)
- 빈 평면을 탭 → 메모 작성 시트 → 저장
- 잠시 후 앵커 위치에 구(球) 마커가 보이는지
- 마커 탭 → 상세 시트에서 사진 + AI 설명이 보이는지

---

## 프로젝트 구조 (요약)

```
app/src/main/
├── java/com/arnote/app/
│   ├── App.kt                      # Hilt Application + Firebase 초기화
│   ├── MainActivity.kt             # Compose 네비게이션 엔트리
│   ├── ar/CloudAnchorManager.kt    # host / resolve 래퍼
│   ├── data/
│   │   ├── model/                  # Space / Memo / AppUser
│   │   ├── repository/             # SpaceRepository / MemoRepository
│   │   └── remote/GeminiVisionClient.kt
│   ├── ui/
│   │   ├── auth/                   # 익명 로그인
│   │   ├── space/                  # GPS 기반 공간 목록 / 생성
│   │   ├── ar/                     # ARSceneView, 탭 → host, 마커 picking
│   │   └── memo/                   # 작성·상세·수정·삭제 Bottom Sheet
│   ├── util/LocationHelper.kt
│   └── di/AppModule.kt
└── res/                            # 테마, 아이콘, 문자열
```

## 주요 흐름

1. **메모 생성**: 탭 → `frame.hitTest()` → `CloudAnchorManager.hostAnchor()` → `Storage` 업로드 → `GeminiVisionClient.describeScene()` → `Firestore.add()`
2. **메모 수신**: `MemoRepository.observeMemos()` (SnapshotListener Flow) → 새 anchorId 마다 `resolveAnchor()` → `AnchorNode + SphereNode` 추가
3. **메모 상세 / 수정 / 삭제**: 마커 탭 시 ARCore camera 행렬로 화면 좌표 투영하여 가장 가까운 메모를 선택 → BottomSheet → Repository 업데이트 → Firestore Flow 가 다시 흘려보내면 UI/씬 자동 갱신

---

## 개발 단계 체크포인트

- [x] Gradle 스캐폴딩 / Hilt
- [x] Firebase Auth(익명) + Firestore + Storage
- [x] GPS 기반 공간 목록·생성
- [x] ARCore Cloud Anchor host / resolve
- [x] 메모 작성 / 사진 캡처 / AI 설명 (모델 폴백)
- [x] Firestore 실시간 동기화
- [x] 메모 상세 보기 BottomSheet
- [x] 메모 수정 / 삭제 (작성자 권한, Storage 이미지까지 정리)
- [ ] 멀티 기기 resolve 검증
- [ ] 오프라인 큐잉
- [ ] 팀 / 권한 모델

---

## 더 읽어보기

- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — 시스템 다이어그램, 레이어, 동기화 예산
- [`docs/SETUP.md`](docs/SETUP.md) — Firebase / GCP / Gemini 콘솔 단계별 스크린샷 가이드
- [`docs/TEAM_ONBOARDING.md`](docs/TEAM_ONBOARDING.md) — 새 팀원 온보딩 체크리스트
- [`CONTRIBUTING.md`](CONTRIBUTING.md) — 브랜치 / 커밋 / PR 규칙
- [`firestore.rules`](firestore.rules) — 운영 보안 규칙
