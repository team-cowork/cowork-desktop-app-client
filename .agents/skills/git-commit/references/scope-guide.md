# Commit Scope Selection Guide

## Source of Truth

Commit scopes and PR title scopes use the same values. The allowed values are in `allowedScopes` in the CI workflow:

- `.github/workflows/cowork-ci.yml`

Read this list before you choose a scope. Do not copy the list into a document. Do not shorten a value or use another name for it.

CI validates PR titles only, so past commit subjects can contain scopes that are not allowed. Do not use commit history to choose a scope.

## Select the Scope

1. Run `git diff --name-only`.
2. This repository has one app module (`composeApp`), so choose the feature domain of the change, not a directory. Desktop OS integration, packaging, and in-app update use `desktop`. For example, a direct message screen change maps to `dm`.
3. If the change is in one domain, use that domain's value.
4. If the change is in several domains or applies to the whole repository, use `global`. Agent skills and shared documents also use `global`.
5. If the change is to build or deployment pipelines, use `ci/cd`.

Use one scope for each commit and PR title.

## Examples

| Wrong | Correct | Reason |
|-------|---------|--------|
| `fix(auth): 로그인 버그 수정` | `fix(authorization): 로그인 버그 수정` | `auth` is not in `allowedScopes` |
| `[auth] 토큰 검증 수정` | `[authorization] 토큰 검증 수정` | `auth` is not in `allowedScopes` |
| `update(common): 유저 엔티티 수정` | `update(user): 엔티티 필드 추가` | A profile change belongs to `user` |
| `fix(deploy): 배포 대기 시간 수정` | `fix(ci/cd): 배포 대기 시간 수정` | `deploy` is not in `allowedScopes` |

## Correct Cross-cutting Usage

```
refactor(global): 공통 예외 처리 로직 개선
update(ci/cd): GitHub Actions 워크플로우 최적화
```
