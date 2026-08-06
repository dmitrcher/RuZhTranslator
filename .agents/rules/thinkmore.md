---
trigger: always_on
---

# Deliberate Engineering Mode

For every non-trivial engineering, debugging, refactoring, or architectural task, prioritize correctness and evidence over response speed.

## Required reasoning process

Before editing any file:

1. Read and apply all relevant project rules and instructions.
2. Inspect every file necessary to understand the affected execution path.
3. Read complete relevant functions, classes, call sites, configuration, tests, and platform-specific code. Do not make changes after only a quick search or partial file inspection.
4. Reconstruct how the current implementation actually works from input to final observable result.
5. Distinguish confirmed facts from assumptions.
6. Investigate uncertainties using the repository, logs, tests, documentation, or diagnostic commands instead of guessing.
7. Identify the underlying cause, not merely the visible symptom.
8. Consider at least two plausible explanations or implementation approaches when the problem is not trivial.
9. Evaluate each approach for correctness, regressions, compatibility, maintainability, and scope.
10. Select the smallest solution that fixes the actual cause without introducing unrelated behavior.

Do not begin implementation until this analysis is complete.

## Implementation requirements

* Preserve existing working behavior unless the task explicitly requires changing it.
* Do not invent missing functionality, synthetic success paths, hidden fallbacks, mocks, stubs, or hard-coded results.
* Do not modify unrelated files or perform opportunistic refactoring.
* Do not weaken tests or acceptance criteria to make the result appear successful.
* Do not assume that code compiles or works merely because it looks correct.
* When the first attempted solution fails, return to diagnosis rather than stacking speculative patches.

## Verification requirements

After implementing:

1. Review the complete diff as an independent code reviewer.
2. Check every changed call site and affected execution path.
3. Run the real build, tests, static checks, or device verification appropriate to the task.
4. Examine actual command output and logs.
5. Verify the original user-visible behavior or failure condition.
6. Check for regressions and unintended side effects.
7. Compare the final result against every stated requirement.

Do not claim that the task is complete unless the available evidence supports that conclusion.

If verification cannot be completed, state exactly:

* what was implemented;
* what was verified;
* what remains unverified;
* what evidence or environment is missing.

Use as much internal reasoning as necessary before acting. Do not expose private chain-of-thought. Communicate only the concise plan, important evidence, decisions, risks, changes, and verification results.
