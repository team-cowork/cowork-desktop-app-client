# 팀 아이콘 업로드 API

팀 아이콘은 **팀을 만든 뒤** Presigned URL로 업로드합니다. 업로드 URL 발급에 `teamId`가 필요하므로
`POST /teams`는 더 이상 `iconUrl`을 받지 않습니다. (기준: `cowork-server` `v20261129.0`, `cowork-team`)

---

## 흐름 요약

```
클라이언트                                   서버                    S3
   │  1. POST /teams { name, description }    │                       │
   │ ───────────────────────────────────────► │                       │
   │  201 TeamResponse { id, ... }            │                       │
   │ ◄─────────────────────────────────────── │                       │
   │  2. POST /teams/icon/presigned           │                       │
   │     { teamId, contentType }              │                       │
   │ ───────────────────────────────────────► │                       │
   │  { uploadUrl, objectKey }                │                       │
   │ ◄─────────────────────────────────────── │                       │
   │  3. PUT {uploadUrl} (바이트)              │                       │
   │ ────────────────────────────────────────────────────────────────►│
   │  4. POST /teams/icon/confirm { objectKey }                       │
   │ ───────────────────────────────────────► │                       │
   │  { iconUrl }                             │                       │
   │ ◄─────────────────────────────────────── │                       │
   │  5. PATCH /teams/{teamId}/icon { iconUrl }                       │
   │ ───────────────────────────────────────► │                       │
   │  { iconUrl }                             │                       │
   │ ◄─────────────────────────────────────── │                       │
```

## 1. 팀 생성

```http
POST /teams
Content-Type: application/json

{ "name": "백엔드팀", "description": "서버 개발 팀" }
```

응답 `201 Created` — `TeamResponse` (`id`, `name`, `description`, `iconUrl`, `ownerId`, `createdAt`, `updatedAt`).

## 2. Presigned URL 발급

```http
POST /teams/icon/presigned
Content-Type: application/json

{ "teamId": 1, "contentType": "image/png" }
```

- `contentType` 허용값: `image/jpeg`, `image/png`, `image/webp`
- 팀 관리 권한이 없으면 `403`

응답: `{ "uploadUrl": "https://...", "objectKey": "..." }`

## 3. S3 직접 업로드

```http
PUT {uploadUrl}
Content-Type: image/png

(바이너리 이미지 데이터)
```

## 4. 업로드 확인

```http
POST /teams/icon/confirm
Content-Type: application/json

{ "objectKey": "..." }
```

응답: `{ "iconUrl": "https://cdn.../team-icons/..." }`

## 5. 팀 아이콘 적용

```http
PATCH /teams/{teamId}/icon
Content-Type: application/json

{ "iconUrl": "https://cdn.../team-icons/..." }
```

응답: `{ "iconUrl": "..." }`. 아이콘 제거는 `DELETE /teams/{teamId}/icon` (`204`).

---

## 클라이언트 연결 지점

- `TeamApi.generateIconPresignedUrl(accessToken, teamId, contentType)` → `putIconToS3` → `confirmIconUpload` → `updateIcon`
- `TeamRepository.replaceTeamIcon(teamId, bytes, contentType)`가 2~5단계를 묶습니다.
- `MainStoreFactory.createTeam()`은 팀을 만든 뒤 아이콘이 있으면 `replaceTeamIcon`을 호출합니다.
  아이콘 업로드만 실패하면 팀은 남기고 오류 메시지를 보여 줍니다.
