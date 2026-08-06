# Workspace Agent Operating Rules (.agents/AGENTS.md)

See primary repository rules file: [AGENTS.md](file:///Users/dmitrijcerednicenko/Documents/antigravityide/RuZhTranslator/AGENTS.md)

---

## Universal Project Rules

1. **Core Principle**: Follow the approved implementation plan, task requirements, acceptance criteria, and existing project architecture. Autonomy applies to implementation details, not to redefining expected results or product behavior.
2. **No Simulations / Fake Success**: Do not replace failing features with stubs, fabricated results, synthetic audio tones, or unrequested virtual engines. Mocks/fakes are permitted only for isolated unit tests or when explicitly required by plan.
3. **Failure-Handling Procedure**: Record failure evidence ➔ Locate failing stage ➔ Identify root cause ➔ Make smallest justified fix ➔ Re-verify original test without weakening.
4. **TTS & Speech Rules**: Validate the real pipeline (models, locale, tokenizer, audio buffers, PCM encoding, playback engine). Do not create unrequested sound generators or substitute engines to make playback tests pass.
5. **No Unrequested Product Functionality**: Do not add new user-facing features, screens, cloud services, telemetry, or hidden fallback behaviors unless explicitly requested or technically required.
6. **Priority Order**: User instructions > Approved plan > Technical spec > Acceptance criteria/tests > Existing architecture > Agent preference.
7. **Handling Ambiguity**: For minor ambiguity, choose conservative interpretation. For major ambiguity, stop and request clarification.
8. **Minimal Change Scope**: Modify only required files; preserve working systems and compatibility.
9. **Verification & Truthful Reporting**: Distinguish between code written, compiled, unit tested, and verified on real physical devices. Never report expected results as observed.
10. **Required Task Workflow**: State Goal, Constraints, Plan, Verification before implementation, and Completed, Verified, Not Verified, Deviations afterward.
11. **Governing Principle**: Do not optimize for the appearance of success. Implement and verify the actual behavior requested.
