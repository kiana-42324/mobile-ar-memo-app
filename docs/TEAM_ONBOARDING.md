# 신규 팀원 온보딩 체크리스트

이 문서는 "오늘 합류한 팀원이 이 문서 하나만 보고 당일 커밋까지 가능하게" 만들기 위한 체크리스트입니다.

## 0. 관리자가 미리 해줘야 하는 것들

> (팀 관리자가 아래 4가지를 선행해 주세요. 신규 팀원 본인이 진행할 수 있는 건 **1~4 단계**입니다.)

- [ ] GitHub 저장소 **Collaborator** 초대
- [ ] **Firebase Console** → 프로젝트 설정 → 사용자 및 권한 → Editor 권한 추가
- [ ] **GCP Console** → IAM → Viewer 또는 Editor 권한 추가
- [ ] (선택) GitHub Projects / Issues 보드 권한 부여

---

## 1. 개발 환경 준비

| 항목 | 버전 / 메모 |
|---|---|
| JDK | 17 (Android Gradle Plugin 8.x 필수) |
| Android Studio | Hedgehog (2023.1) 이상 |
| Git | 2.30+ |
| ARCore 지원 실기기 | [지원 기기 목록](https://developers.google.com/ar/devices) |
| USB 디버깅 허용 | 기기 개발자 옵션에서 활성화 |

OS 별 Android SDK 기본 경로 (`local.properties` 에 들어갈 값):

- **macOS**: `~/Library/Android/sdk`
- **Linux**: `~/Android/Sdk`
- **Windows**: `C:\Users\<username>\AppData\Local\Android\Sdk`

---

## 2. 저장소 클론 + 로컬 설정

```bash
git clone <repo-url> mobile_ar_memo_app
cd mobile_ar_memo_app
cp local.properties.example local.properties
```

`local.properties` 를 열어 두 줄만 채우면 됩니다.

- `sdk.dir` — 위 경로 중 본인 OS 에 맞는 값
- `GEMINI_API_KEY` — [aistudio.google.com/apikey](https://aistudio.google.com/apikey) 에서 **본인 개인 키** 발급 후 입력

> 💡 팀 공용 키를 받지 말고 개인 키를 만드세요. 할당량이 사람 수만큼 나뉘지 않고, 키 유출 시 다른 팀원에게 영향이 없습니다.

---

## 3. `google-services.json` 받기 (Firebase)

1. [Firebase Console](https://console.firebase.google.com/) 접속 → 본 프로젝트 선택
    - 프로젝트가 안 보이면 관리자가 Editor 권한을 안 준 상태. 슬랙에 핑.
2. 톱니바퀴 아이콘 → **프로젝트 설정**
3. "내 앱" 섹션에서 Android 앱 (`com.arnote.app`) 찾기
4. **`google-services.json` 다운로드** 버튼 클릭
5. 다운로드한 파일을 **`app/google-services.json`** 에 저장

> 이 파일은 `.gitignore` 에 포함돼 있어 커밋되지 않습니다. 각자 받아서 자기 머신에 보관합니다.

---

## 4. ARCore Cloud Anchor 사용 권한 (SHA-1 등록)

Cloud Anchor 는 Android 앱 패키지명 + 디버그 키스토어 SHA-1 지문 조합으로 인증합니다.
**모든 팀원의 디버그 SHA-1 이 등록돼 있어야** Cloud Anchor host/resolve 가 성공합니다.

### 4-1. 본인 SHA-1 뽑기

```bash
keytool -list -v \
  -keystore ~/.android/debug.keystore \
  -alias androiddebugkey \
  -storepass android \
  -keypass android
```

출력 중 `SHA1:` 라인을 복사 (`AB:CD:EF:...` 형식).

### 4-2. SHA-1 등록 요청

관리자에게 아래 내용으로 슬랙 핑을 날리세요.

> "ARNote Cloud Anchor 권한 추가 부탁드립니다.
> 계정: your@email.com
> 패키지: com.arnote.app
> 디버그 SHA-1: AB:CD:EF:..."

관리자가 [GCP Console → APIs & Services → Credentials](https://console.cloud.google.com/apis/credentials) 의 Android OAuth 클라이언트에 추가해주면 보통 몇 분 안에 적용됩니다.

### 4-3. 검증

실기기에서 앱 실행 → 공간 생성 → 빈 평면 탭 → 메모 작성 → 저장. 로그캣에서 다음이 보이면 성공입니다.

```
ArMemoViewModel: 공간 고정 중...
CloudAnchorManager: host ok: ua-xxxxxx
```

`host failed: ERROR_NOT_AUTHORIZED` 가 뜨면 SHA-1 등록이 아직 안 됐거나, 잘못된 키스토어로 빌드 중인 상태입니다.

---

## 5. 첫 빌드 & 실행

```bash
./gradlew clean
./gradlew assembleDebug
```

또는 Android Studio 에서 ▶︎ Run.

실기기를 USB 로 연결하고 USB 디버깅을 허용한 상태여야 합니다.

### 자주 나는 에러와 해결

| 증상 | 원인 / 해결 |
|---|---|
| `Could not resolve com.google.ar:core` | 인터넷 또는 방화벽 이슈. VPN 해제 후 재시도 |
| `Missing file: google-services.json` | 3 단계를 건너뛴 것 |
| `GEMINI_API_KEY empty — check local.properties` 로그 | 2 단계 누락 또는 빌드 캐시. Clean → Rebuild |
| `host failed: ERROR_NOT_AUTHORIZED` | 4 단계 SHA-1 등록 필요 |
| 앱은 뜨는데 카메라가 까맣고 권한 팝업 없음 | Settings → App → ARNote → 권한에서 카메라 수동 허용 |

---

## 6. 동작 확인 시나리오

- [ ] 앱 최초 실행 시 위치·카메라 권한 허용
- [ ] 공간 목록 화면 → 새 공간 생성
- [ ] 공간 진입 → 평면이 인식될 때까지 몇 초 둘러보기
- [ ] 빈 평면 탭 → 메모 작성 시트 → 저장
- [ ] 잠시 후 앵커에 구(球) 마커가 뜸
- [ ] 마커 탭 → 상세 시트에 사진 + AI 설명
- [ ] 본인 메모에는 수정/삭제 버튼이 보임
- [ ] 수정 → 저장하면 텍스트가 즉시 반영됨
- [ ] 삭제 → 마커가 사라지고 Firestore 에서도 지워져 있음

---

## 7. 첫 기여 만들어보기

추천 "good first issue":

1. 공간 목록에서 내가 만든 공간 뱃지 표시
2. 메모 상세 시트의 Cloud Anchor ID 복사 버튼
3. 메모 작성 시 다크/라이트 테마 토글
4. 에러 토스트 국제화 (영문 문자열 리소스 분리)

브랜치를 따서 작업 → PR 생성 → 리뷰어 지정. 자세한 규칙은 [`CONTRIBUTING.md`](../CONTRIBUTING.md) 참조.

---

## 막히면

- 설치 단계 문제 → 이 문서의 "자주 나는 에러" 표 먼저 확인
- 빌드 / 런타임 에러 → 로그캣 필터를 `ArMemoViewModel|GeminiVisionClient|CloudAnchorManager|ArFrameUtil` 로 좁혀서 복사
- 해결 안 되면 슬랙 `#arnote` 채널에 로그 + 재현 단계를 붙여 질문

환영합니다 🎉
