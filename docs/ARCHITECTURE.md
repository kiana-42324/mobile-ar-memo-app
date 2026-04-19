# ARNote 아키텍처

## 1. 시스템 개요

```
┌──────────────────────┐       Firestore SnapshotListener        ┌────────────────────────┐
│  Android Device A    │ ◀─────────────────────────────────────▶ │  Android Device B      │
│ (ARCore + SceneView) │                                          │ (ARCore + SceneView)   │
└─────────┬────────────┘                                          └──────────┬─────────────┘
          │ 1) hostCloudAnchor(pose)                                         │
          │    └── GCP: ARCore Cloud Anchor Service                          │
          │ 2) upload JPEG → Firebase Storage                                │
          │ 3) Gemini 1.5 Flash describe scene                               │
          │ 4) Firestore `/spaces/{id}/memos`                                │
          │                                                                  │
          └────────────── real-time event <1s ───────────────────────────────┘
                                                          │
                                                          ▼
                                                 resolveCloudAnchor(id)
                                                 → 동일 물리 좌표 재현
                                                 (평균 ~15cm 오차)
```

## 2. 모듈/레이어

| 레이어 | 패키지 | 책임 |
|---|---|---|
| Presentation | `ui.space`, `ui.ar`, `ui.memo`, `ui.theme` | Compose 화면, ViewModel, UI 상태 |
| Domain-lite | — (리포지토리가 도메인 역할) | MVP 단계라 별도 UseCase 층 없음 |
| Data | `data.model`, `data.repository`, `data.remote` | Firestore/Storage 접근, Gemini API |
| AR | `ar` | ARCore Session 호환 래퍼, Cloud Anchor host/resolve |
| Util | `util`, `di` | Location, Hilt 모듈 |

## 3. 주요 클래스 맵

- **`CloudAnchorManager`** — `hostCloudAnchorAsync` / `resolveCloudAnchorAsync` 를 suspend 함수로 감쌈. 1년 TTL Persistent Cloud Anchor 사용.
- **`SpaceRepository`** — Firestore `spaces` 컬렉션을 `SnapshotListener` 로 구독, 클라이언트에서 현재 위치 기준 거리순 정렬.
- **`MemoRepository`** — `spaces/{id}/memos` 서브컬렉션 CRUD + Storage 업로드. 삭제 시 Storage 이미지(`memos/{spaceId}/{cloudAnchorId}.jpg`) 도 best-effort 로 정리.
- **`GeminiVisionClient`** — `generativelanguage.googleapis.com/v1beta/models/<model>:generateContent` REST 엔드포인트 호출. **모델 폴백 체인**(`gemini-flash-latest` → `2.5-flash` → `2.5-flash-lite` → `1.5-flash-latest` → `1.5-flash-8b-latest`) 으로 429/404/403 시 다음 모델로 자동 전환.
- **`ArMemoViewModel`** — 위 모듈 오케스트레이션 + 메모 생성/수정/삭제. `currentUserId` 노출로 UI 에서 "본인 메모만 수정/삭제" 판정.
- **`ArFrameUtil`** — AR 프레임 → JPEG. 1순위 `frame.acquireCameraImage()` (YUV_420_888 → NV21 → JPEG + 90° 회전), 실패 시 PixelCopy 폴백. PixelCopy 만 쓰면 일부 기기에서 GL surface 캡처가 검정색으로 나오는 문제를 해결함.
- **`MemoDetailSheet`** — 상세 보기 BottomSheet. 작성자일 때만 수정/삭제 액션 노출, 삭제는 AlertDialog 확인 단계 포함.

## 4. 실시간 동기화 예산

| 단계 | 목표 | 측정 포인트 |
|---|---|---|
| 현장 탭 → Anchor host 완료 | ~3–6초 | ARCore Cloud Anchor 호스팅 시간 (네트워크 + 맵핑 품질 의존) |
| JPEG 업로드 | <1초 | 평균 크기 200–400 KB |
| Gemini 응답 | 1–3초 | Flash 모델은 vision 요청에 일반적으로 <3s |
| Firestore write → peer read | <1초 | 스펙 요구 "2초 이내"를 충분히 만족 |

**총 사용자 체감(자기 기기)**: 5–10초 메모 저장 / **피어 기기 반영**: 일반적으로 <1초

> 메모 텍스트 수정/삭제처럼 AR 호스팅이 없는 업데이트는 Firestore 단일 hop으로 200–500ms.

## 5. 15cm 이내 위치 재현 보장 조건

1. `Config.CloudAnchorMode.ENABLED` + ARCore 1.20+ Persistent Anchor 사용
2. 호스팅 시 충분한 시각적 특징(feature points)을 3–5초간 스캔 — `FeatureMapQuality` ≥ SUFFICIENT
3. 재현 시 같은 공간을 동일 각도에서 비추도록 UI 가이드(이번 MVP에서는 "주변을 천천히 둘러보세요" 토스트 수준)
4. 실내 저조도/광택면에서는 정확도 저하 — 조명 보정 UI 피드백을 향후 단계에 추가

## 6. 데이터 모델 (Firestore)

```
/spaces/{spaceId}
  name: string
  location: geopoint
  createdBy: uid
  memberCount: number
  createdAt: timestamp

/spaces/{spaceId}/memos/{memoId}
  title: string
  content: string
  cloudAnchorId: string       # Persistent Anchor ID (ARCore)
  authorId: uid
  authorName: string
  imageUrl: string            # Storage download URL
  aiDescription: string       # Gemini output
  createdAt: timestamp
  updatedAt: timestamp
```

### Firestore / Storage 보안 규칙

운영 규칙은 저장소 루트의 [`firestore.rules`](../firestore.rules) 와 [`storage.rules`](../storage.rules) 에서 관리합니다.
콘솔에서 직접 편집하지 말고, 두 파일을 수정한 PR 을 머지한 뒤 배포해 주세요.

## 7. 스케일 전환 전략 (후속 단계)

- **GeoHash 기반 공간 목록** — 현재는 전체를 받아 클라이언트에서 정렬. 수백 개 이상이 되면 `geohash` 필드를 추가해 prefix range query 로 교체.
- **이미지 최적화** — 현재는 원본 JPEG 업로드. Cloud Function trigger 로 2K 리사이즈 + WebP 변환.
- **AI 파이프라인 분리** — 클라이언트 직호출 대신 Cloud Function 으로 라우팅(키 보호, 비용 관리, 재시도).
- **오프라인 편집** — Firestore 내장 persistent cache 는 읽기/쓰기 모두 오프라인 지원. Cloud Anchor 는 온라인 필수이므로 "pending anchor" 로 큐잉 후 온라인 복귀 시 일괄 업로드.

## 8. 보안 노트

- `GEMINI_API_KEY` 는 `local.properties` → `BuildConfig` 로 주입. 릴리즈 빌드에서는 서버 프록시 사용 권장.
- `google-services.json` 은 `.gitignore` 에 추가됨. 소스 관리 시 **절대 커밋하지 말 것**. 팀원은 Firebase Console 에서 각자 내려받아 `app/` 에 배치.
- Anonymous Auth → 사용자가 팀 소속으로 승격될 때 커스텀 클레임 + 이메일 링크 인증으로 전환 가능.
- Firestore 규칙이 저장소(`firestore.rules`) 와 운영 콘솔 간 동기화되지 않으면 사고 원인이 됨. 변경 시 PR 로만 반영.

## 9. 팀 협업 / 배포

- **신규 팀원 온보딩**: [`docs/TEAM_ONBOARDING.md`](TEAM_ONBOARDING.md)
- **브랜치 / 커밋 / PR 규칙**: [`../CONTRIBUTING.md`](../CONTRIBUTING.md)
- **CI**: `.github/workflows/android.yml` 가 PR 마다 `assembleDebug` + `lintDebug` 실행. `GOOGLE_SERVICES_JSON` (base64), `GEMINI_API_KEY` 를 레포 시크릿으로 등록해야 돌아감.
- **디버그 키스토어 SHA-1** 은 팀원마다 다르므로 ARCore Cloud Anchor 용 OAuth Android 클라이언트에 각자 등록 필요.
