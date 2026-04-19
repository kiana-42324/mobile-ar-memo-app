# 기여 가이드

이 프로젝트에 기여할 때 지켜야 할 브랜치·커밋·PR·리뷰 규칙입니다.
규모가 작은 팀이라 최소한의 제약만 두고, 필요하면 PR 리뷰에서 합의합니다.

---

## 브랜치 전략

**Trunk-based + short-lived feature branches**

- `main` — 항상 빌드 가능한 상태 유지. 보호 브랜치 (직접 push 금지, PR 필수).
- `feature/<짧은-설명>` — 새 기능 (`feature/memo-reactions`, `feature/gps-geohash-query`)
- `fix/<짧은-설명>` — 버그 수정 (`fix/anchor-null-crash`)
- `chore/<짧은-설명>` — 의존성 업그레이드, 문서, CI 등 (`chore/update-agp`)

브랜치는 가능한 한 **72시간 이내에 머지**되게 작게 쪼개주세요. 오래 살아 있는 브랜치는 충돌 지옥의 시작입니다.

---

## 커밋 메시지

[Conventional Commits](https://www.conventionalcommits.org/) 를 느슨하게 따릅니다.

```
<type>(<scope>): <subject>
```

**type**

| type | 용도 |
|---|---|
| `feat` | 새 기능 |
| `fix` | 버그 수정 |
| `refactor` | 동작 변화 없는 코드 개선 |
| `docs` | README / 주석 |
| `chore` | 빌드·CI·의존성 |
| `test` | 테스트 추가/수정 |
| `style` | 포맷팅 (ktlint) |

**scope** 예시: `ar`, `memo`, `auth`, `repo`, `ui`, `ci`, `build`

**예시**

```
feat(memo): add edit and delete actions in detail sheet
fix(ar): dispose orphan AnchorNodes when memo removed from flow
refactor(gemini): extract model fallback chain
chore(build): bump AGP to 8.4.1
docs(readme): add ARCore SHA-1 registration step
```

subject 는 **영어 또는 한글** 아무거나 괜찮지만, 한 저장소 안에서는 섞지 말아주세요. (현재 저장소 기본: 한글 + 영어 type).

---

## Pull Request

### 작성 요령

PR 설명에 아래 네 가지를 적어주세요. 템플릿은 `.github/pull_request_template.md` 에 있습니다.

1. **무엇을 했는지 (What)** — 한두 줄 요약
2. **왜 했는지 (Why)** — 기능/버그 배경, 관련 이슈 번호
3. **테스트 (How tested)** — 어떤 기기에서, 어떤 시나리오를 돌려봤는지
4. **스크린샷 / 영상** — UI 변경이 있다면 필수, AR 동작 변경은 짧은 화면녹화 권장

### 리뷰

- 최소 **리뷰어 1명의 approve** 가 필요합니다.
- 자신의 PR 을 스스로 머지하지 말고, 승인자 또는 작성자 중 마지막으로 확인한 사람이 머지하세요.
- 리뷰 의견에 답할 때는 "수정했습니다" 한 줄보다, 어떤 커밋에서 어떻게 바꿨는지 가볍게 언급해 주세요.
- "nit:" (nitpick) 접두는 "반영은 선택사항" 이라는 신호로 사용합니다.

### 머지 방식

**Squash merge 권장.** 작은 커밋들을 하나로 압축해서 `main` 히스토리를 깔끔하게 유지합니다.

---

## 코드 스타일

- Kotlin 공식 스타일 가이드 + `ktlint`
- 들여쓰기 4 spaces, 줄 길이 120자 권장
- Compose Composable 이름은 PascalCase, 나머지는 일반 Kotlin 컨벤션
- `@HiltViewModel` / `@Inject` 주입을 우선하고, 전역 싱글톤 직접 참조는 지양
- 새 외부 라이브러리는 PR 설명에 사유와 대체재 검토 내용을 적어주세요

### 디렉토리 배치 원칙

- UI 상태(`State`, `Event`) 는 해당 ViewModel 파일 안에 둡니다.
- Firestore 문서 모델(`Memo`, `Space`) 과 UI 모델은 분리하지 않습니다 (MVP 단계 — 나중에 필요하면 `ui/model/` 로 분리).

---

## 커밋 전 로컬 체크

```bash
./gradlew assembleDebug     # 빌드 실패 없이
./gradlew ktlintCheck       # 스타일 위반 없이 (ktlint 도입 후)
```

CI 에서 동일 명령을 돌리지만, 로컬에서 먼저 돌리면 피드백이 10배 빠릅니다.

---

## 이슈 관리

GitHub Issues (또는 Projects 보드) 사용. 라벨 최소 집합만 운영합니다.

- `bug` / `feature` / `chore` / `docs`
- `priority: high` / `priority: low`
- `good first issue` — 신규 팀원용
- `blocked` — 외부 의존으로 막힌 작업

커밋 / PR 에서 이슈를 참조하려면 `Closes #12`, `Refs #14` 같이 써주세요.

---

## AR / Firebase 변경 시 주의

- **Firestore 스키마 변경** 은 PR 설명에 **마이그레이션 영향**을 반드시 적으세요 (기존 문서 호환성, 기본값 등).
- **`firestore.rules`** 는 Firebase Console 에서 바꾸지 말고 이 저장소의 파일을 수정해서 PR 을 여세요. 운영 상태의 규칙이 저장소 상태와 어긋나면 보안 사고 원인이 됩니다.
- **ARCore / SceneView 의존성 업그레이드** 는 실기기 2대 이상에서 동작 확인 후 PR.

---

## 비밀 키가 실수로 커밋됐다면

1. 즉시 해당 키를 **revoke** (Gemini: AI Studio 콘솔에서 삭제 / Firebase: 프로젝트 설정에서 재발급)
2. `git filter-repo` 또는 `bfg` 로 히스토리에서 제거
3. 모든 팀원에게 알리고 force-push 일정 공유
4. PR 제목에 `[SECURITY]` 태그 달고 사후 조치 정리

실수는 흔합니다. 조용히 덮지 말고 가능한 빨리 공유하는 게 피해를 최소화합니다.
