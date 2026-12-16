# KongLog 백엔드

Spring Boot 4.1, Java 25, Gradle로 만든 API 서버입니다. DB는 PostgreSQL이고 테이블 변경은 Flyway로 관리합니다.

## 준비물

- JDK 25
- Docker (로컬 DB용)

## 실행

저장소 루트에서 로컬 DB를 먼저 띄웁니다.

```bash
docker compose -f infra/local/compose.yaml up -d
```

그다음 이 폴더에서 서버를 실행합니다.

```bash
./gradlew bootRun
```

http://localhost:8080/api/ping 에서 `{"status":"ok","service":"konglog-backend"}`가 보이면 정상입니다.

## 테스트용 글 넣기

화면을 만들며 확인할 글을 로컬 DB에 넣습니다. 서버를 한 번 실행해 테이블이 만들어진 뒤에, 저장소 루트에서 실행합니다.

```bash
docker compose -f infra/local/compose.yaml exec -T db psql -U konglog -d konglog < infra/local/seed.sql
```

- 게시 글 24개와 초안 2개가 들어갑니다. 끝나면 상태별 글 수가 출력됩니다.
- 여러 번 실행해도 결과가 같습니다. 슬러그가 같은 글만 덮어쓰고, 직접 써 넣은 글은 건드리지 않습니다.
- 로컬 전용입니다. Flyway 파일이 아니라서 배포 환경의 DB에는 들어가지 않습니다.
- 발행일이 같은 글, 태그가 없는 글처럼 일부러 넣어 둔 경우는 `infra/local/seed.sql` 맨 위에 적혀 있습니다.

## 관리자 계정 만들기

관리자 계정은 DB에 직접 넣습니다. 서버에는 계정을 만들거나 관리자 권한을 주는 기능이 없습니다. 서버를 한 번 실행해 테이블이 만들어진 뒤에 합니다.

해시(비밀번호를 복원할 수 없게 바꾼 값)는 그냥 넣으면 두 곳에 기록으로 남습니다. 아래 순서는 두 곳을 모두 막습니다.

| 남는 곳 | 남는 것 | 막는 방법 |
| --- | --- | --- |
| DB 로그(`docker logs`) | `insert`나 `update`가 실패하면 그 문장과 넣으려던 줄이 해시째 남습니다 | 3번의 `set log_min_messages = panic;` |
| 컨테이너 안의 `psql` 입력 기록(`/root/.psql_history`) | 접속한 화면에서 친 문장이 남습니다 | 2번의 `HISTFILE` 옵션. 4번과 5번처럼 `\prompt`로 넣은 값은 이 옵션이 없어도 남지 않습니다 |

1. 비밀번호를 해시로 바꿉니다. 비밀번호를 두 번 묻고, 입력한 글자는 화면에 보이지 않습니다.

   ```bash
   docker run --rm -it httpd:2.4-alpine htpasswd -nBC 10 admin
   ```

   `admin:$2y$10$...` 한 줄이 나옵니다. `admin:` 뒤의 `$2y$`부터 끝까지가 해시입니다. `admin`은 이 도구가 요구하는 자리 채우기라서 쓰이지 않습니다.

   비밀번호는 앞의 72바이트까지만 쓰입니다. 영문과 숫자는 72자, 한글은 한 글자가 3바이트라 24자입니다. 더 길게 지어도 경고가 없고, 72바이트 뒤의 글자는 틀리게 넣어도 로그인됩니다.

2. 저장소 루트에서 DB에 접속합니다. 윈도우에서는 PowerShell에서 실행합니다. Git Bash는 `/dev/null`을 `nul`로 바꿔 넘겨서, 입력 기록이 꺼지지 않고 컨테이너 안의 `nul`이라는 파일에 남습니다.

   ```powershell
   docker compose -f infra/local/compose.yaml exec db psql -U konglog -d konglog --set=HISTFILE=/dev/null
   ```

   아래 3~6번은 접속한 화면에서 **한 번에 한 줄씩** 넣습니다. 여러 줄을 한꺼번에 붙여 넣으면 `\prompt`가 다음 줄을 값으로 받습니다.

3. 실패한 문장이 DB 로그에 남지 않게 합니다. 지금 접속에만 적용되므로 다시 접속하면 다시 실행합니다.

   ```sql
   set log_min_messages = panic;
   ```

4. 이메일을 넣습니다. 실행하면 `이메일:`이 나오고, 그 뒤에 입력한 값을 `email`이라는 이름으로 기억합니다.

   ```
   \prompt '이메일: ' email
   ```

5. 같은 방법으로 해시를 넣습니다. `해시:` 뒤에 1번의 해시를 붙여 넣습니다. `admin:`은 빼고 `$2y$`부터 넣습니다.

   ```
   \prompt '해시: ' hash
   ```

6. 계정을 넣습니다. 4번과 5번에서 넣은 값이 들어가므로 고치지 않고 그대로 실행합니다. `INSERT 0 1`이 나오면 된 것입니다.

   ```sql
   insert into member (email, password_hash, is_admin) values (:'email', '{bcrypt}' || :'hash', true);
   ```

- 해시를 터미널 명령 줄에 직접 쓰지 않습니다. 터미널의 명령 기록에 남고, `$` 뒤의 글자를 터미널이 다른 값으로 바꿉니다.
- 6번이 실패하면 화면에는 해시가 든 줄(`Failing row contains ...`)이 나옵니다. 화면을 다른 곳에 옮기지 않습니다.
- 비밀번호 원문은 어디에도 적지 않습니다. 저장소, 이슈, 문서에 넣지 않습니다.
- 이메일은 대소문자를 구분하지 않습니다. 대소문자만 다른 이메일로는 계정을 하나 더 만들 수 없습니다.
- 이메일에 앞뒤 공백, 탭, 줄바꿈이 섞여 있으면 DB가 받지 않습니다. 그런 이메일로는 로그인할 수 없기 때문입니다.

### 비밀번호나 관리자 여부를 바꿀 때, 계정을 지울 때

`member`를 바꾼 다음에 그 이메일의 세션을 지웁니다. 실패한 `update`도 해시를 DB 로그에 남기므로 계정을 만들 때와 같은 순서로 접속합니다.

1. 위의 2~4번을 합니다. 비밀번호를 바꿀 때는 1번으로 새 해시를 만들어 5번까지 합니다.

2. 하려는 일의 명령 **하나만** 실행합니다.

   ```sql
   -- 비밀번호 바꾸기
   update member set password_hash = '{bcrypt}' || :'hash' where lower(email) = lower(:'email');

   -- 관리자 여부 바꾸기
   update member set is_admin = false where lower(email) = lower(:'email');

   -- 계정 지우기
   delete from member where lower(email) = lower(:'email');
   ```

   `UPDATE 1`이나 `DELETE 1`이 나오면 된 것입니다. `0`이면 그 이메일의 계정이 없는 것이니 위의 4번부터 다시 합니다.

3. 그 이메일로 로그인해 있던 세션을 모두 지웁니다.

   ```sql
   delete from spring_session where lower(principal_name) = lower(:'email');
   ```

- 3번을 빠뜨리면 이미 로그인한 세션이 그대로 살아 있습니다. 세션에는 로그인하던 순간의 정보(이메일, 관리자 여부)가 담기고, 그 뒤로는 `member`를 다시 보지 않기 때문입니다. 예전 비밀번호로 로그인한 세션도, 관리자였을 때의 세션도, 지운 계정의 세션도 계속 쓸 수 있습니다.
- 기다려도 끝나지 않습니다. 세션은 요청이 올 때마다 14일씩 늘어납니다.
- 세션 쿠키가 새어 나갔다고 의심해서 비밀번호를 바꾸는 경우에 특히 3번이 필요합니다. 비밀번호만 바꾸면 새어 나간 쿠키는 계속 쓸 수 있습니다.
- 순서를 지킵니다. 세션을 먼저 지우면 `member`를 바꾸기 전까지 예전 비밀번호로 다시 로그인할 수 있습니다.
- 3번을 하면 그 이메일로 로그인해 있던 브라우저가 모두 로그아웃됩니다. 전에 받은 쿠키로 `/api/auth/me`를 부르면 401입니다. 다시 로그인하면 됩니다.

## 로그인 확인하기

브라우저 없이 명령으로 확인하는 방법입니다. 쿠키는 `cookies.txt`에 담습니다.

```bash
# 1. CSRF 토큰 받기. 응답의 token 값을 아래 명령의 <토큰> 자리에 넣습니다.
curl -c cookies.txt -b cookies.txt http://localhost:8080/api/auth/csrf

# 2. 로그인
curl -c cookies.txt -b cookies.txt -H "X-CSRF-TOKEN: <토큰>" -H "Content-Type: application/json"   -d '{"email":"내 이메일","password":"내 비밀번호"}' http://localhost:8080/api/auth/login

# 3. 내 정보. {"email":"...","admin":true}가 나옵니다.
curl -b cookies.txt http://localhost:8080/api/auth/me

# 4. 로그아웃. 로그인하면 앞서 받은 토큰은 쓸 수 없으니 1번을 다시 해서 새 토큰을 넣습니다.
curl -c cookies.txt -b cookies.txt -X POST -H "X-CSRF-TOKEN: <새 토큰>" http://localhost:8080/api/auth/logout
```

- CSRF 토큰은 다른 사이트가 로그인한 사람의 브라우저를 이용해 몰래 보내는 요청을 막는 값입니다. 내용을 바꾸는 요청(`POST`, `PUT`, `DELETE`)에는 이 값을 `X-CSRF-TOKEN` 헤더에 넣어야 하고, 없으면 403입니다.
- 3번까지 한 뒤 서버를 껐다 켜고 3번을 다시 해도 로그인이 유지됩니다. 세션을 DB에 저장하기 때문입니다.
- 14일 동안 요청이 없으면 로그인이 끝납니다. 요청이 올 때마다 다시 14일로 늘어납니다.

## 관리자 글 API 확인하기

관리자가 글을 쓰고, 고치고, 게시하고, 지우는 API입니다. 주소는 모두 `/api/admin/`으로 시작하고 관리자만 부를 수 있습니다. 위 "로그인 확인하기"의 2번까지 한 뒤, 토큰을 다시 받아(1번) 아래 명령의 `<토큰>` 자리에 넣습니다.

```bash
# 1. 초안 만들기. 제목만 있으면 됩니다. 응답의 id와 version을 아래에서 씁니다.
curl -b cookies.txt -H "X-CSRF-TOKEN: <토큰>" -H "Content-Type: application/json"   -d '{"title":"첫 글"}' http://localhost:8080/api/admin/posts

# 2. 고치기. 다섯 칸을 모두 보내고, 읽을 때 받은 version을 함께 넣습니다.
curl -b cookies.txt -X PUT -H "X-CSRF-TOKEN: <토큰>" -H "Content-Type: application/json"   -d '{"title":"첫 글","slug":"first-post","summary":"요약","content":"# 본문","tags":["Spring"],"version":0}' http://localhost:8080/api/admin/posts/<id>

# 3. 게시. http://localhost:8080/api/posts 에 나옵니다.
curl -b cookies.txt -X POST -H "X-CSRF-TOKEN: <토큰>" http://localhost:8080/api/admin/posts/<id>/publish

# 4. 게시 취소. /api/posts 에서 사라집니다.
curl -b cookies.txt -X POST -H "X-CSRF-TOKEN: <토큰>" http://localhost:8080/api/admin/posts/<id>/unpublish

# 5. 목록(초안 포함)과 글 한 편
curl -b cookies.txt http://localhost:8080/api/admin/posts
curl -b cookies.txt http://localhost:8080/api/admin/posts/<id>

# 6. 삭제
curl -b cookies.txt -X DELETE -H "X-CSRF-TOKEN: <토큰>" http://localhost:8080/api/admin/posts/<id>
```

| 방법과 주소 | 하는 일 |
| --- | --- |
| `GET /api/admin/posts` | 초안을 포함한 글 목록. 마지막 수정 시각 최신순. `?status=DRAFT` 또는 `?status=PUBLISHED`로 거릅니다 |
| `POST /api/admin/posts` | 새 글을 초안으로 만들기 |
| `GET /api/admin/posts/{id}` | 글 한 편 |
| `PUT /api/admin/posts/{id}` | 제목, 슬러그, 요약, 본문, 태그를 통째로 바꾸기 |
| `POST /api/admin/posts/{id}/publish` | 게시 |
| `POST /api/admin/posts/{id}/unpublish` | 게시 취소 |
| `DELETE /api/admin/posts/{id}` | 삭제 |
| `GET /api/admin/tags` | 전체 태그의 이름(`name`)과 글 수(`postCount`). 이름순. 글 수는 초안도 세고, 어느 글에도 붙지 않은 태그는 0입니다 |

- 초안은 제목만 있으면 저장됩니다. 게시하려면 제목, 슬러그, 요약, 본문이 모두 있어야 합니다.
- 슬러그(글 주소에 쓰는 이름)는 영문 소문자, 숫자, 하이픈만 씁니다. 하이픈은 낱말 사이에 하나씩만 씁니다. 예: `first-post`
- 발행일은 처음 게시할 때 정해집니다. 게시를 취소했다가 다시 게시해도 처음 날짜를 유지합니다.
- 수정일(독자에게 보이는 날짜)은 한 번이라도 게시한 글의 본문을 고쳤을 때 기록됩니다.
- 버전(`version`)은 글이 바뀔 때마다 달라지는 숫자입니다. 2번을 같은 `version`으로 한 번 더 보내면 409입니다. 글을 읽은 뒤에 다른 곳에서 글이 바뀌었다는 뜻입니다. 그래도 저장하려면 주소 끝에 `?overwrite=true`를 붙입니다.
- 오류 응답에는 종류를 알려 주는 `code`가 있습니다: `INVALID_INPUT`(400), `MISSING_FOR_PUBLISH`(400), `POST_NOT_FOUND`(404), `SLUG_DUPLICATED`(409), `VERSION_CONFLICT`(409).
- 로그인하지 않고 부르면 401, 관리자가 아니면 403입니다.

## 초안 API 확인하기

개발 작업을 하던 AI가 글을 초안으로 올리고 다듬는 API입니다. 주소는 `/api/drafts`로 시작하고, 요청 헤더에 넣은 토큰으로만 부를 수 있습니다. 쿠키와 CSRF 토큰은 쓰지 않습니다.

토큰은 서버 설정값(환경 변수 `DRAFT_API_TOKEN`)에 하나만 둡니다. 토큰을 만들어 서버를 띄울 때 넣습니다.

```bash
# 토큰 만들기. 64자가 나옵니다.
openssl rand -hex 32

# 토큰을 넣어 서버 실행
DRAFT_API_TOKEN=<토큰> ./gradlew bootRun
```

```bash
# 1. 초안 만들기. 제목만 있으면 됩니다. 응답의 id를 아래에서 씁니다.
curl -H "Authorization: Bearer <토큰>" -H "Content-Type: application/json"   -d '{"title":"first draft"}' http://localhost:8080/api/drafts

# 2. 목록과 한 편
curl -H "Authorization: Bearer <토큰>" http://localhost:8080/api/drafts
curl -H "Authorization: Bearer <토큰>" http://localhost:8080/api/drafts/<id>

# 3. 고치기. 다섯 칸을 모두 보냅니다. 보내지 않은 칸은 비워집니다.
curl -X PUT -H "Authorization: Bearer <토큰>" -H "Content-Type: application/json"   -d '{"title":"first draft","slug":"first-draft","summary":"summary","content":"# body","tags":["Spring"]}' http://localhost:8080/api/drafts/<id>

# 4. 토큰 없이 부르면 401입니다.
curl -i http://localhost:8080/api/drafts
```

| 방법과 주소 | 하는 일 |
| --- | --- |
| `GET /api/drafts` | 초안 목록. 초안 상태인 글만, 마지막 수정 시각 최신순. 요약과 본문은 없습니다 |
| `POST /api/drafts` | 새 글을 초안으로 만들기 |
| `GET /api/drafts/{id}` | 초안 한 편 |
| `PUT /api/drafts/{id}` | 제목, 슬러그, 요약, 본문, 태그를 통째로 바꾸기 |

- 토큰이 없거나 틀리면 401입니다. `DRAFT_API_TOKEN`을 넣지 않고 서버를 띄우면 초안 API의 모든 요청이 401입니다. 토큰이 32자보다 짧아도 쓰지 않고 모든 요청이 401입니다. 그때는 서버를 띄울 때 로그에 이유가 한 줄 나옵니다.
- 초안 상태인 글만 다룹니다. 관리자 글 API로 게시한 글은 이 API에서 없는 글과 같습니다. 조회와 수정이 404이고 `code`는 `DRAFT_NOT_FOUND`입니다. 게시를 취소하면 다시 다룰 수 있습니다.
- 게시하거나 지우는 주소는 없습니다. 요청에 `status` 같은 칸을 넣어도 읽지 않습니다. 검토하지 않은 글이 공개되는 일을 막기 위해서입니다. 게시와 삭제는 관리자 글 API로 합니다.
- 이 API로 만든 글은 게시하기 전까지 `/api/posts`에 나오지 않습니다.
- 수정할 때 버전을 확인하지 않습니다. 대신 바뀐 것이 있으면 글의 버전이 달라집니다. 에디터가 그 글을 열어 두고 있었다면 저장할 때 409(`VERSION_CONFLICT`)를 받습니다.
- 제목, 슬러그, 요약, 본문, 태그 이름의 규칙은 관리자 글 API와 같습니다.
- 오류 응답의 `code`: `INVALID_INPUT`(400), `DRAFT_NOT_FOUND`(404), `SLUG_DUPLICATED`(409).
- 이 토큰으로 관리자 주소(`/api/admin/`)는 부를 수 없습니다. 401입니다. 반대로 관리자로 로그인한 쿠키만으로 초안 API를 부를 수도 없습니다.
- 요청 본문은 UTF-8이어야 합니다. Windows의 Git Bash에서 `-d` 뒤에 한글을 직접 쓰면 다른 글자 방식으로 보내져 400(`JSON parse error: Invalid UTF-8`)이 납니다. 한글이 든 본문은 UTF-8 파일에 담아 `--data-binary @파일`로 보냅니다.
- 토큰은 저장소, 이슈, 문서에 적지 않습니다. 토큰을 바꾸려면 환경 변수의 값을 바꾸고 서버를 다시 띄웁니다. 예전 토큰은 그때부터 쓸 수 없습니다.

## 이미지 올리기 확인하기

글에 넣을 이미지를 올리고 주소를 받는 API입니다. 하는 일은 같고 부르는 쪽만 다릅니다.

| 방법과 주소 | 누가 | 확인 방법 |
| --- | --- | --- |
| `POST /api/admin/images` | 관리자 화면 | 세션 쿠키와 CSRF 토큰 |
| `POST /api/drafts/images` | 글을 쓰는 AI | 초안 API의 토큰 |

파일은 `multipart/form-data`(파일을 보내는 표준 형식)의 `file` 칸에 하나 넣습니다. 성공하면 201이고 `{"url":"..."}`가 옵니다. 이 주소를 본문에 `![설명](주소)`로 넣습니다.

```bash
# 초안 API로 올리기
curl -H "Authorization: Bearer <토큰>" -F "file=@photo.png" http://localhost:8080/api/drafts/images

# 관리자로 올리기. 위 "로그인 확인하기"의 2번까지 한 뒤 CSRF 토큰을 다시 받아 넣습니다.
curl -b cookies.txt -H "X-CSRF-TOKEN: <토큰>" -F "file=@photo.png" http://localhost:8080/api/admin/images
```

| 상태 | `code` | 언제 |
| --- | --- | --- |
| 400 | `INVALID_INPUT` | `file` 칸이 없거나 파일이 비어 있음 |
| 400 | `IMAGE_TYPE_NOT_ALLOWED` | PNG, JPEG, WebP, GIF가 아니거나 깨진 파일 |
| 413 | `IMAGE_TOO_LARGE` | 파일이 10MB(10,485,760바이트)를 넘음 |
| 502 | `IMAGE_UPLOAD_FAILED` | 저장하지 못함. S3가 거절했거나 연결되지 않았습니다. 이유는 서버 로그에 남습니다 |
| 503 | `IMAGE_STORAGE_NOT_CONFIGURED` | S3 설정값이 없음 |

- 종류는 파일 이름이 아니라 내용으로 확인합니다. 이름만 `.png`인 파일은 받지 않습니다. SVG는 파일 안에 스크립트를 넣을 수 있어서 받지 않습니다.
- 사진에 든 찍은 곳, 찍은 시각, 기종 같은 부가 정보는 지우고 저장합니다. 휴대폰 사진에서 집 위치가 드러나는 일을 막기 위해서입니다. 사진의 방향과 색 정보는 남기고 화질은 바뀌지 않습니다. GIF는 지우지 않습니다.
- 저장하는 파일 이름은 서버가 새로 짓습니다. 같은 파일을 두 번 올리면 주소가 두 개 생깁니다.
- 올린 이미지의 목록을 보거나 지우는 API는 없습니다.
- `./gradlew bootRun`으로 띄우면 S3 대신 이 폴더의 `local-images/`에 저장하고, `http://localhost:8080/local-images/`로 시작하는 주소로 보여 줍니다. 저장소에는 올라가지 않습니다. 배포 환경에는 이 주소가 없습니다.
- 로컬에서도 아래 "설정값"의 `IMAGE_S3_` 값 네 개를 넣고 띄우면 진짜 S3에 올립니다.

## API 문서

초안 API의 주소, 인증 방법, 요청과 응답의 모양과 예시가 담긴 문서입니다. springdoc-openapi가 코드를 읽어 자동으로 만듭니다. AI가 이 문서만 보고 초안 API를 부를 수 있게 하는 것이 목적입니다.

| 주소 | 내용 |
| --- | --- |
| http://localhost:8080/api/docs | 문서(OpenAPI 형식의 JSON). 로그인도 토큰도 없이 볼 수 있습니다 |
| http://localhost:8080/api/docs/ui | 문서를 브라우저로 보는 화면(Swagger UI). `./gradlew bootRun`에서만 켜집니다 |

- 문서에는 초안 API만 나옵니다. 관리자 API, 로그인 API, 독자용 API는 넣지 않았습니다.
- 화면에서 직접 불러 보려면 오른쪽 위 "Authorize"에 토큰을 넣습니다.
- 배포 환경에서는 문서(JSON)만 열려 있고 화면은 꺼져 있습니다. 화면은 관리자 로그인 쿠키와 같은 주소에서 돌아서, 화면에 취약점이 생기면 관리자 로그인이 악용될 수 있기 때문입니다. 화면은 `springdoc.swagger-ui.enabled` 설정으로 켜고 끕니다. 기본값은 꺼짐이고 `./gradlew bootRun`이 켭니다.
- 문서의 설명 글은 `DraftController`, `DraftImageController`와 `DraftRequest`, `DraftResponse` 등에 붙인 설명(`@Operation`, `@Schema`)에서 나옵니다. API를 바꾸면 그 설명도 함께 고칩니다.
- 서버를 띄울 때 `SpringDoc /api/docs endpoint is enabled by default`라는 경고가 한 줄 나옵니다. 문서(JSON)를 열어 두기로 정한 것이라 그대로 둡니다.

## 명령

| 명령 | 하는 일 |
| --- | --- |
| `./gradlew bootRun` | 서버 실행 |
| `./gradlew test` | 테스트. 로컬 DB가 떠 있어야 합니다 |
| `./gradlew build` | 테스트 후 실행 파일 만들기 |

테스트는 로컬 DB 안의 `konglog_test` 스키마(테이블을 담는 별도 공간)만 씁니다. 개발하며 넣어 둔 글과 섞이지 않고, 테스트가 끝나면 넣은 데이터를 되돌리거나 지웁니다. 설정은 `src/test/resources/application-test.yaml`에 있습니다.

## 구조

- `src/main/java/my/konglog`: 코드. 기능별로 폴더를 나눕니다 (`post`, `tag`, `image`, `member`, `auth`, `ping`)
- `src/main/resources/application.yaml`: 설정
- `src/main/resources/db/migration`: 테이블 변경 파일. `V7__add_comment.sql`처럼 번호를 올려 추가하고, 한번 적용된 파일은 고치지 않습니다

## 설정값

| 환경 변수 | 기본값 | 설명 |
| --- | --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/konglog` | DB 주소 |
| `DB_USERNAME` | `konglog` | DB 사용자 |
| `DB_PASSWORD` | `konglog` | DB 비밀번호. 기본값은 로컬 전용입니다 |
| `CORS_ALLOWED_ORIGINS` | 없음 (`./gradlew bootRun`에서는 `http://localhost:3000`) | 다른 주소의 화면이 브라우저에서 이 API를 부르도록 허락할 주소. 쉼표로 여러 개를 넣습니다. 비어 있어도 요청을 막지 않습니다. 아래 "`CORS_ALLOWED_ORIGINS`가 하는 일"에 자세히 적었습니다 |
| `SESSION_COOKIE_SECURE` | `true` (`./gradlew bootRun`에서는 `false`) | 세션 쿠키를 HTTPS에서만 보낼지. 배포 환경은 HTTPS라서 기본값을 그대로 씁니다. 로컬은 HTTP라서 끕니다 |
| `DRAFT_API_TOKEN` | 없음 | 초안 API(`/api/drafts`)를 부를 때 요청 헤더에 넣는 토큰. 비밀값입니다. 32자 이상이어야 합니다. 없거나 짧으면 초안 API의 모든 요청이 401입니다. 위 "초안 API 확인하기"에 만드는 방법이 있습니다 |
| `IMAGE_S3_BUCKET` | 없음 | 이미지를 올릴 S3 버킷(파일을 담는 곳)의 이름 |
| `IMAGE_S3_REGION` | 없음 | 버킷이 있는 AWS 지역. 예: `ap-northeast-2` |
| `IMAGE_S3_ACCESS_KEY` | 없음 | 이미지용 접속 키의 아이디. 비밀값입니다. 올리는 권한(`s3:PutObject`)만 있으면 됩니다 |
| `IMAGE_S3_SECRET_KEY` | 없음 | 이미지용 접속 키의 비밀값 |
| `IMAGE_BASE_URL` | `https://images.konglog.my` (`./gradlew bootRun`에서는 `http://localhost:8080/local-images`) | 이미지 주소의 앞부분. 글 본문에 저장되므로 한번 쓰기 시작하면 바꾸기 어렵습니다 |

`IMAGE_S3_` 값 네 개 가운데 하나라도 비어 있으면 앱은 그대로 뜨고 이미지 업로드만 503입니다. 서버를 띄울 때 빠진 값의 이름이 로그에 한 줄 나옵니다.

관리자 계정과 비밀번호는 환경 변수로 받지 않습니다. 위의 "관리자 계정 만들기"대로 DB에 넣습니다.

### `CORS_ALLOWED_ORIGINS`가 하는 일

CORS는 다른 주소(도메인이나 포트가 다른 곳)의 화면이 브라우저에서 이 API를 부르는 것을 서버가 허락해 주는 설정입니다. 이 값은 허락할 주소의 목록입니다. 값이 비어 있을 때와 주소가 들어 있을 때의 동작이 다릅니다.

| 값 | 동작 |
| --- | --- |
| 비어 있음 (배포 환경) | CORS 규칙을 등록하지 않습니다. 어느 주소에서 온 요청도 403으로 막지 않고, 허락하는 응답 헤더도 붙이지 않습니다 |
| 주소가 들어 있음 (`./gradlew bootRun`) | 목록에 있는 주소에는 허락하는 응답 헤더를 붙입니다. 목록에 없는 다른 주소에서 온 요청은 403입니다. 읽기만 하는 요청(`GET`)도 403입니다 |

- 배포 환경은 값을 넣지 않습니다. 화면과 API가 같은 도메인이라 허락할 다른 주소가 없습니다. 값이 비어 있으므로 같은 사이트의 로그인 화면이 보낸 요청은 막히지 않습니다.
- 값이 비어 있으면 다른 주소의 화면은 허락을 받지 못합니다. 서버는 요청을 받아 처리하지만 허락하는 헤더를 붙이지 않아서, 브라우저가 그 화면에 응답을 넘겨주지 않습니다. 사전 요청(브라우저가 본 요청 전에 보내는 확인 요청)에도 허락하는 헤더가 붙지 않습니다.
- 어느 주소에서 온 요청인지는 브라우저가 붙이는 `Origin` 헤더로 봅니다. `Origin`이 없는 요청(`curl` 등)과 `Origin`이 서버가 요청을 받은 주소와 같은 요청은 이 검사를 받지 않습니다.
- 로컬에서 프론트를 3000이 아닌 포트로 띄우면 그 주소가 목록에 없어서, 브라우저가 보낸 요청(로그인 등)이 403이고 본문은 `Invalid CORS request`입니다. 그때는 백엔드를 띄울 때 이 값에 그 주소를 넣습니다. 값을 넣으면 기본값 `http://localhost:3000`을 대신하므로, 둘 다 쓰려면 둘 다 적습니다.

  ```bash
  CORS_ALLOWED_ORIGINS=http://localhost:3000,http://localhost:3100 ./gradlew bootRun
  ```

- 값이 있을 때는 같은 사이트의 요청도 목록에 없으면 막힐 수 있습니다. 백엔드는 프록시(Caddy) 뒤에서 HTTP로 요청을 받아서, 브라우저가 붙인 `Origin: https://konglog.my`를 자기 주소와 다른 주소로 봅니다. 로컬에서 그런 모양의 요청을 보내면 403입니다. 배포 환경에 값을 넣지 않는 이유입니다. 실제 서버에서 본 것은 아닙니다.
- 다른 사이트가 로그인한 사람의 브라우저를 이용해 몰래 보내는 요청을 막는 것은 CORS가 아닙니다. CSRF 토큰과 세션 쿠키의 `SameSite=Lax`(다른 사이트에서 보낸 요청에는 링크를 눌러 들어올 때만 쿠키를 보내는 설정)가 막습니다. 이 값이 비어 있어도 그대로 동작합니다.
