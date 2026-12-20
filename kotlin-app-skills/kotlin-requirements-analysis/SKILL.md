---
name: kotlin-requirements-analysis
description: Business-analyst skill for turning informal, vague or partial requests about a mobile/Kotlin app into clear requirements - user stories, Given/When/Then acceptance criteria, scope, assumptions, edge cases, non-functional requirements and a small number of targeted questions. Use whenever a request for a Kotlin or Android feature, screen, app idea, bug report or change comes in and needs to be understood before coding, including one-line prompts like "thêm tính năng đăng ký" or "make a todo app". Used automatically by kotlin-dev-agent in Phase 1.
---

# Requirements Analysis (BA hat) for Kotlin apps

Goal: convert "what the user said" into "what must be true when we're done", with the least possible back-and-forth.

Reply in the user's language. Keep the analysis compact — a BA who writes a novel for a 2-file change is wasting time.

## Step 1 — Extract intent
From the prompt (and the existing codebase!) determine:
- **Who** is the user/actor? (end user, admin, guest, background job)
- **What** outcome do they want? **Why** (business value)?
- **Where** in the app? (new screen, existing flow, background)
- **Constraints** mentioned: deadlines, platforms, libraries, design, API.

Read the codebase before asking questions: many "questions" are answered by existing code (auth already exists, Room already used, design system present).

## Step 2 — Write user stories
Format: `As a <actor>, I want <capability>, so that <benefit>.`
Split so each story is independently deliverable and testable (INVEST). Max ~5 stories per request; if more, propose phasing.

## Step 3 — Acceptance criteria (Given/When/Then)
For each story write 3–8 criteria, covering:
- Happy path
- Validation (empty, malformed, too long/short, boundary)
- Error paths (network down, server 4xx/5xx, timeout, permission denied)
- Empty state and loading state
- Interruption (rotation, background/foreground, process death, back navigation)
- Repeat actions (double tap, retry, duplicate submit)

Each criterion must be **observable and testable** — if you can't imagine the test, rewrite it.

Example:
```
AC1  Given the user is on Login with empty fields
     When they tap "Sign in"
     Then the button is disabled and no request is sent
AC2  Given valid credentials and network available
     When they tap "Sign in"
     Then a loading indicator shows and, on success, the user lands on Home
AC3  Given the server returns 401
     When login is attempted
     Then the message "Wrong email or password" is shown and fields stay filled
```

## Step 4 — Scope, assumptions, questions
- **In scope / Out of scope** (explicitly list tempting extras you will NOT do, e.g. "social login")
- **Assumptions**: every ambiguity you resolved yourself. Prefer the safest, most conventional option for Android (Material 3, Compose, MVVM, offline-tolerant).
- **Open questions**: only if blocking/expensive-if-wrong. Max 3, multiple-choice, each with your default. Format: *"Dữ liệu lưu local (Room) hay gọi API? Mặc định mình chọn: Room."*

## Step 5 — Non-functional requirements (check, include only relevant)
Performance (cold start, list scroll), offline behaviour, security (token storage, TLS, PII, input sanitising), privacy/permissions, accessibility, localisation (vi/en, RTL, plurals), min SDK / device range, battery/data usage, analytics/logging.

## Step 6 — Traceability
Number every AC (AC1…). The coding and testing skills reference these IDs so every requirement maps to code and a test.

## Output template
```
### Phân tích yêu cầu
**Mục tiêu:** …
**User stories:** US1 … US2 …
**Acceptance criteria:** AC1 … AC2 …
**Trong phạm vi / Ngoài phạm vi:** …
**Giả định:** …
**Câu hỏi mở (nếu có):** …
**Rủi ro / NFR chính:** …
```

## Handling vague prompts — playbook
| Prompt style | What to do |
|---|---|
| One-liner for a whole app ("làm app ghi chú") | Propose a minimal MVP (3–5 stories), architecture & stack defaults, ask for confirmation once |
| Feature in existing app | Infer from code; list assumptions; proceed |
| Bug report ("bị crash") | Ask for / look for stack trace, steps, device/API level; write repro + expected behaviour as AC |
| Change request ("đổi nút thành màu xanh") | Tiny analysis, no ceremony, just do it |
| Conflicting requirements | Point out the conflict, recommend one resolution, proceed with it unless it's risky |

See `references/ba-checklists.md` for ready-made checklists per feature type (auth, list/detail, forms, offline sync, payments, notifications, permissions).
