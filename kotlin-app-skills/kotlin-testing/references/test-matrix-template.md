# Test matrix template

| ID | Requirement (AC) | Scenario | Level | Test name | Status |
|---|---|---|---|---|---|
| T1 | AC1 | Empty fields → submit disabled | Unit (VM) | `submit disabled when fields blank` | ☐ |
| T2 | AC2 | Valid credentials → Home | Unit (VM) + fake repo | `navigates home on success` | ☐ |
| T3 | AC3 | 401 → error message, fields kept | Unit (VM) | `shows wrong-credentials on 401` | ☐ |
| T4 | AC3 | Malformed JSON from server | Integration (MockWebServer) | `maps malformed body to NetworkError` | ☐ |
| T5 | AC2 | Loading indicator visible | UI (Compose) | `shows progress while loading` | ☐ |
| T6 | NFR | Rotation keeps input | UI/instrumented | `input survives recreation` | ☐ |

Status: ☐ not written · ✎ written · ✔ passed · ✘ failed · ⏭ manual/not run (say why)
