# 보안 정책

## 지금 당장 해야 할 일 (저장소를 public 이나 팀 공유로 전환하기 전에)

1. **`local.properties` 가 커밋되지 않았는지 확인**

   ```bash
   git ls-files | grep local.properties
   ```

   출력이 있으면 반드시 제거:

   ```bash
   git rm --cached local.properties
   git commit -m "chore: stop tracking local.properties"
   ```

2. **`app/google-services.json` 도 동일 확인**

   ```bash
   git ls-files | grep google-services.json
   ```

   출력이 있으면 제거 후 커밋.

3. **이미 히스토리에 들어갔다면** `git filter-repo` 또는 [bfg-repo-cleaner](https://rtyley.github.io/bfg-repo-cleaner/) 로 히스토리에서 제거하고 force-push. 그리고 해당 **API 키를 반드시 revoke / rotate** 합니다. 단순히 최신 커밋에서 지우는 것은 의미 없습니다 — 과거 커밋을 clone 한 사람은 여전히 키를 볼 수 있습니다.

---

## 비밀 값 목록과 보관처

| 값 | 보관처 | 어떻게 받나 |
|---|---|---|
| `GEMINI_API_KEY` | 각 개발자의 `local.properties` | [aistudio.google.com/apikey](https://aistudio.google.com/apikey) 에서 개인 키 발급 |
| `app/google-services.json` | 각 개발자 로컬, gitignored | Firebase Console → 프로젝트 설정 → "내 앱" → 다운로드 |
| 디버그 keystore | 각 개발자 `~/.android/debug.keystore` | Android Studio 가 최초 빌드 시 자동 생성 |
| 릴리즈 keystore (미정) | 1Password 팀 볼트 | 배포 담당자에게 문의 |
| CI 시크릿 (`GOOGLE_SERVICES_JSON`, `GEMINI_API_KEY`) | GitHub Actions Secrets | 저장소 Settings → Secrets and variables → Actions |

## 유출 발생 시

1. **즉시 키 revoke / rotate** — 히스토리 정리보다 먼저
2. Firebase Console → Auth / Firestore / Storage 에서 이상 트래픽 여부 확인
3. Gemini / GCP 콘솔에서 사용량 모니터링 → 비정상 호출이 보이면 비용 한도 먼저 설정
4. 사후 처리 이슈를 GitHub 에 `[SECURITY]` 태그로 열어 모든 팀원에게 공지

## 권한 최소화 가이드

- Firebase / GCP 권한은 "Editor" 보다 "Firestore User" / "Storage Admin" 등 역할을 좁혀 부여
- 외부 인턴 · 프리랜서에게는 **Viewer** 만 주고, 쓰기 필요 시 한시적 권한으로 교체
- 프로덕션 (배포용) Firebase / GCP 프로젝트는 개발용과 별도로 두는 것을 권장 — 현재는 단일 프로젝트 사용 중
