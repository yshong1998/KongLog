# KongLog 인프라

프론트엔드와 백엔드를 띄우는 실행 환경입니다. 로컬 개발용 DB, 서버용 구성, 서버를 만들며 한 일의 기록이 있습니다. 블로그는 https://konglog.my 에 떠 있습니다.

## 폴더

| 폴더 | 내용 |
| --- | --- |
| `local/` | 로컬 개발용 DB. 실행 방법은 루트 [README.md](../README.md)의 "로컬에서 실행"에 있습니다 |
| `docker/` | Docker 이미지를 만드는 파일 |
| `server/` | 서버용 구성. Caddy, Next.js, Spring Boot, PostgreSQL을 함께 띄웁니다. 배포 스크립트(`deploy.sh`)도 여기 있습니다 |
| `setup/` | 서버를 처음 만들 때 한 일을 순서대로 적은 문서 |

자동 검사와 자동 배포의 설정은 저장소 루트의 `.github/workflows/`에 있습니다.

## Docker 이미지

이미지는 프로그램과 실행에 필요한 것을 한데 묶은 것입니다. 서버에는 Java를 따로 깔지 않고 이 이미지를 받아 띄웁니다.

명령은 모두 저장소 루트에서 실행합니다.

### 백엔드

만들기:

```bash
docker build -f infra/docker/backend.Dockerfile -t konglog-backend:local backend
```

- 마지막의 `backend`는 빌드 대상 폴더입니다.
- 테스트는 돌리지 않습니다. 테스트는 DB가 필요해서 자동 검사가 맡습니다.
- 최종 이미지에는 실행 파일과 Java 실행 환경만 들어갑니다. 소스 코드와 Gradle은 들어가지 않습니다.

띄우기(로컬 DB가 떠 있어야 합니다):

```bash
docker run --rm -p 8080:8080 \
  -e DB_URL=jdbc:postgresql://host.docker.internal:5432/konglog \
  -e DB_USERNAME=konglog \
  -e DB_PASSWORD=konglog \
  konglog-backend:local
```

http://localhost:8080/api/ping 이 답하면 정상입니다.

- `host.docker.internal`은 컨테이너 안에서 내 컴퓨터를 가리키는 주소입니다. 컨테이너 안의 `localhost`는 컨테이너 자신이라서 로컬 DB에 닿지 않습니다.
- 위의 계정과 비밀번호는 로컬 전용입니다. 서버에서는 쓰지 않습니다.
- 8080 포트를 이미 쓰고 있으면 `-p 18080:8080`처럼 앞의 숫자를 바꿉니다.

설정은 띄울 때 환경 변수로 넣습니다.

| 환경 변수 | 설명 |
| --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | DB 주소와 계정. 뜻은 [backend/README.md](../backend/README.md)의 "설정값"에 있습니다 |
| `JAVA_TOOL_OPTIONS` | Java에 넘길 옵션. 메모리 상한을 여기에 넣습니다. 예: `-e JAVA_TOOL_OPTIONS="-Xmx256m"` |

`-Xmx`는 Java가 객체를 담는 공간(힙)의 상한입니다. 컨테이너가 쓰는 전체 메모리는 이보다 큽니다. 서버에서 쓸 값은 서버용 Compose를 만들 때 정합니다.

### 프론트엔드

만들기:

```bash
docker build -f infra/docker/frontend.Dockerfile -t konglog-frontend:local frontend
```

- 백엔드가 떠 있지 않아도 만들어집니다. 글 데이터는 이미지를 만들 때가 아니라 화면을 요청받을 때 가져옵니다.
- 최종 이미지에는 빌드 결과와 실행에 필요한 패키지만 들어갑니다. 소스 코드와 `.env` 파일은 들어가지 않습니다.

띄우기(백엔드가 8080 포트에 떠 있어야 글이 보입니다):

```bash
docker run --rm -p 3000:3000 \
  -e API_BASE_URL=http://host.docker.internal:8080 \
  konglog-frontend:local
```

http://localhost:3000 에서 홈에 최근 글과 태그가 보이면 정상입니다.

설정은 띄울 때 환경 변수로 넣습니다.

| 환경 변수 | 설명 |
| --- | --- |
| `API_BASE_URL` | Next.js 서버가 백엔드를 부를 때 쓰는 주소. 이미지에 들어 있지 않아서 띄울 때 꼭 넣습니다 |
| `NODE_OPTIONS` | Node.js에 넘길 옵션. 메모리 상한을 넣을 때 씁니다. 예: `-e NODE_OPTIONS="--max-old-space-size=256"` |

### 서버에서 쓸 이미지

서버에서 쓸 이미지는 내 컴퓨터가 아니라 GitHub Actions가 만듭니다. 설정은 [.github/workflows/images.yml](../.github/workflows/images.yml)에 있습니다. 서버에서는 만들지 않습니다. 2GB 서버에서 빌드하면 메모리가 모자랍니다.

| 언제 | 하는 일 |
| --- | --- |
| 풀 리퀘스트를 올렸을 때 | 두 이미지가 만들어지는지만 확인합니다. 보관소에 올리지 않습니다 |
| `main`에 합쳐졌을 때 | 검사가 통과하면 두 이미지를 만들어 GitHub의 이미지 보관소(ghcr.io)에 올리고, 이어서 서버에 반영합니다. 아래 "서버에 배포하기"에 있습니다 |

올라가는 이름입니다.

```
ghcr.io/yshong1998/konglog-frontend:<커밋 번호>
ghcr.io/yshong1998/konglog-backend:<커밋 번호>
```

- 태그(`:` 뒤의 값)는 그 이미지를 만든 커밋의 번호 40자입니다. `latest`는 쓰지 않습니다. 서버에 어느 커밋이 떠 있는지 알 수 있고, 이전 번호를 넣으면 이전 이미지로 돌아갈 수 있습니다.
- `main`에 합쳐질 때마다 두 이미지가 같은 번호로 함께 올라갑니다. 프론트엔드만 바뀐 커밋에서도 백엔드 이미지가 올라갑니다. 서버에서는 두 이미지에 같은 번호를 쓰면 됩니다.
- 번호가 없는 커밋도 있습니다. 풀 리퀘스트 안의 커밋, 검사가 실패한 커밋, 배포를 기다리다 취소된 커밋에는 이미지가 없습니다.
- 올라간 이미지는 저장소 첫 화면 오른쪽의 "Packages"에서 봅니다.
- 이미지는 공개로 둡니다. 공개 저장소의 코드로 만든 결과물만 들어 있고 비밀 값은 들어 있지 않습니다. 공개 이미지는 서버가 로그인 없이 받을 수 있어서, 서버에 둘 비밀 값이 하나 줄어듭니다.
- 풀 리퀘스트에서 이 검사가 실패하면 이미지를 만드는 데 필요한 파일이 바뀐 것입니다. 실패한 단계의 기록을 보고, Dockerfile을 고쳐야 하면 인프라 세션이 맡습니다.

## 서버용 구성

`server/compose.yaml`은 서버에서 쓰는 구성입니다. 네 가지를 명령 하나로 함께 띄웁니다.

| 이름 | 하는 일 |
| --- | --- |
| `caddy` | 밖에서 들어오는 요청을 받아 나눠 줍니다. 주소가 `/api`로 시작하면 백엔드로, 나머지는 프론트엔드로 보냅니다. HTTPS 인증서도 받습니다 |
| `frontend` | 화면 (Next.js) |
| `backend` | API 서버 (Spring Boot) |
| `db` | PostgreSQL 18 |

- 밖에 여는 포트는 Caddy의 80과 443뿐입니다. DB와 앱은 컨테이너끼리만 통합니다.
- DB 데이터와 인증서는 볼륨(컨테이너 밖의 저장 공간)에 둡니다. 컨테이너를 다시 만들어도 남습니다.
- 테이블은 백엔드가 뜰 때 Flyway가 만듭니다. `local/seed.sql`은 로컬 전용이라 여기서는 넣지 않습니다.

### 내 컴퓨터에서 띄워 보기

서버 없이 같은 구성을 확인할 때 씁니다. 로컬 개발용 DB(`local/compose.yaml`)가 떠 있어도 함께 띄울 수 있습니다.

1. 위의 "Docker 이미지"대로 백엔드와 프론트엔드 이미지를 만듭니다.
2. 환경 변수 파일을 만들고 `POSTGRES_USER`와 `POSTGRES_PASSWORD`를 채웁니다.
   ```bash
   cp infra/server/.env.example infra/server/.env
   ```
3. 띄웁니다.
   ```bash
   docker compose -f infra/server/compose.yaml up -d
   ```
4. 확인합니다. 내 컴퓨터에서는 Caddy가 직접 만든 인증서를 써서 `-k`(인증서 검사 건너뛰기)를 붙입니다.
   ```bash
   curl -k https://localhost/api/ping
   ```
   브라우저에서는 https://localhost 를 엽니다. 인증서 경고가 나오면 넘어갑니다. 처음에는 글이 없습니다.

내릴 때는 `docker compose -f infra/server/compose.yaml down`을 씁니다. 끝에 `-v`를 붙이면 DB 데이터와 인증서까지 지워집니다.

### 설정값

`server/.env`에 넣습니다. 이 파일은 저장소에 올리지 않습니다. 이름만 적힌 예시는 `server/.env.example`에 있습니다.

| 환경 변수 | 설명 |
| --- | --- |
| `SITE_DOMAIN` | 블로그 주소. 내 컴퓨터에서는 `localhost`, 서버에서는 `konglog.my` |
| `BLOCK_SEARCH_ENGINES` | 검색엔진 수집을 막을지. 없거나 `true`면 막고, `false`일 때만 풉니다. 아래 "검색엔진 수집 차단"에 있습니다 |
| `FRONTEND_IMAGE`, `BACKEND_IMAGE` | 띄울 이미지 이름. 내 컴퓨터에서는 직접 만든 이름(`konglog-frontend:local`), 서버에서는 위 "서버에서 쓸 이미지"의 이름과 커밋 번호 |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | DB 이름과 계정. DB를 처음 띄울 때 이 값으로 만들어집니다. 로컬 개발용 값(`konglog`)을 서버에서 쓰지 않습니다 |

`CORS_ALLOWED_ORIGINS`는 넣지 않습니다. 화면과 API가 같은 도메인이라 필요 없습니다.

### 검색엔진 수집 차단

블로그를 공개하기 전(3단계 전)에는 검색엔진이 수집하지 못하게 막아 둡니다. 서버를 띄우면 주소가 바로 열리는데, 그때는 글이 없고 만드는 중인 화면이라서입니다.

Caddy가 모든 응답에 아래 헤더(응답에 붙는 부가 정보)를 붙입니다. 검색엔진은 이 표시가 있는 주소를 검색 결과에 넣지 않습니다.

```
X-Robots-Tag: noindex, nofollow
```

- `noindex`는 "검색 결과에 넣지 말라", `nofollow`는 "이 화면의 링크를 따라가지 말라"는 뜻입니다.
- 화면과 `/api`에 모두 붙습니다. Caddy가 직접 만드는 오류 응답(앱이 죽었을 때의 502)에도 붙습니다.
- `http://`를 `https://`로 넘기는 응답에는 붙지 않습니다. 넘어간 뒤의 `https://` 응답에 붙어 있어서 그것으로 충분합니다.
- 사람이 여는 것은 막지 않습니다. 주소를 아는 사람은 그대로 볼 수 있습니다.
- `robots.txt`와 사이트맵은 3단계에서 만듭니다. 여기에는 없습니다.

확인:

```bash
curl -skI https://localhost/ | grep -i x-robots-tag
curl -skI https://localhost/api/ping | grep -i x-robots-tag
```

두 명령 모두 `x-robots-tag: noindex, nofollow`가 나오면 막힌 것입니다. 서버에서는 `localhost` 대신 `konglog.my`를 넣고 `-k`를 뺍니다.

#### 푸는 방법

블로그를 공개할 때 한 번 합니다.

1. `server/.env`에서 값을 바꿉니다.
   ```
   BLOCK_SEARCH_ENGINES=false
   ```
2. Caddy를 다시 만듭니다. 환경 변수는 컨테이너를 만들 때 들어가므로 `restart`로는 반영되지 않습니다. Caddy만 1초쯤 끊기고(내 컴퓨터에서 0.5~1.2초) 나머지 셋은 그대로 떠 있습니다.
   ```bash
   docker compose -f infra/server/compose.yaml up -d caddy
   ```
3. 위의 확인 명령을 다시 돌려 아무것도 나오지 않는지 봅니다.

다시 막을 때는 값을 `true`로 되돌리고 2번을 반복합니다.

- 값이 정확히 `false`일 때만 풀립니다. 줄이 없거나, 비었거나, `False`처럼 다르게 적혀 있으면 막힌 채로 있습니다. 실수로 풀리는 것보다 실수로 막혀 있는 쪽이 안전해서입니다.
- 풀어도 검색에 바로 나오지는 않습니다. 검색엔진이 다시 수집하러 올 때까지 시간이 걸립니다.

### 메모리 상한

2GB 서버에 네 가지를 올리므로 컨테이너마다 쓸 수 있는 메모리에 상한(`mem_limit`)을 두었습니다. 상한을 넘은 컨테이너는 멈췄다가 다시 뜹니다. 하나가 메모리를 다 써서 서버 전체가 멈추는 일을 막습니다.

| 이름 | 상한 | 안쪽 설정 | 내 컴퓨터에서 잰 값 | 서버에서 잰 값 |
| --- | --- | --- | --- | --- |
| `backend` | 640MB | 힙 256MB, 메타스페이스 128MB, 코드 캐시 64MB | 358MiB | 358MiB |
| `frontend` | 384MB | Node.js 힙 256MB | 141MiB | 214MiB |
| `db` | 256MB | `shared_buffers` 96MB, 접속 30개까지 | 45MiB | 66MiB |
| `caddy` | 128MB | 없음 | 29MiB | 17MiB |
| 합 | 1,408MB | | 573MiB | 655MiB |

두 값 모두 요청을 보낸 뒤에 잰 것입니다.

정한 이유입니다.

- 서버의 메모리는 1.9GB이고, Docker까지 설치한 서버가 아무것도 띄우지 않았을 때 432MB를 씁니다(2026-11-26에 서버에서 잰 값). 상한의 합(1,408MB)을 더하면 1,840MB로 1.9GB를 넘지 않습니다.
- 여유가 크지 않아서 서버에 스왑(메모리가 모자랄 때 디스크를 대신 쓰는 것) 2GB를 켜 두었습니다. 켜는 방법은 [Lightsail 서버](setup/02-lightsail-server.md)에 있습니다.
- Java는 힙(객체를 담는 공간)만 막으면 전체 사용량이 그보다 커집니다. 힙 상한을 256MB로만 줬을 때 컨테이너는 410MiB를 썼습니다. 그래서 힙 밖의 큰 두 곳(메타스페이스, 코드 캐시)에도 상한을 두고, 컨테이너 상한은 세 값의 합(448MB)에 스레드 등이 쓸 여유를 더해 640MB로 잡았습니다.
- PostgreSQL의 `shared_buffers`(데이터를 메모리에 올려 두는 공간)는 기본값 128MB에서 96MB로 낮췄습니다. 글이 수백 개인 블로그에는 충분합니다.

잰 조건입니다.

- 내 컴퓨터(CPU 10개): 테스트용 글 24개를 넣고 쟀습니다.
- 서버(CPU 2개): 2026-12-03에 처음 띄운 날, 글이 없는 상태에서 요청 240개를 보낸 뒤 쟀습니다. 서버 전체로는 1.9GiB 중 1.1GiB를 썼고, 스왑은 6MiB를 썼습니다. 한 번도 상한을 넘어 멈추지 않았습니다. 잰 방법과 출력은 [도메인 연결과 첫 배포](setup/03-domain-and-first-deploy.md)의 "메모리 재기"에 있습니다.

서버에서 잰 합이 상한의 합의 46%라서 상한은 그대로 둡니다. 글이 늘어난 뒤에 다시 잽니다.

## 서버에 배포하기

`main`에 합쳐지면 konglog.my에 저절로 반영됩니다. 설정은 [.github/workflows/deploy.yml](../.github/workflows/deploy.yml)에 있습니다. 처음 한 번 해 두는 준비(접속 키, GitHub의 비밀 값)는 [자동 배포](setup/04-auto-deploy.md)에 있습니다.

### 도는 순서

`Deploy` 워크플로가 세 가지를 차례로 돌립니다. 앞의 것이 실패하면 뒤의 것은 돌지 않고, 서버는 그대로입니다.

| 차례 | 하는 일 | 설정 |
| --- | --- | --- |
| 1. 검사 | 프론트엔드의 lint, 타입 검사, 빌드와 백엔드 테스트 | `ci.yml`을 부릅니다 |
| 2. 이미지 | 이미지 두 개를 만들어 ghcr.io에 올립니다 | `images.yml`을 부릅니다 |
| 3. 서버에 반영 | 서버에 SSH로 접속해 배포 스크립트를 돌리고, 밖에서 `https://konglog.my`와 `/api/ping`이 열리는지 봅니다 | `deploy.yml`, `server/deploy.sh` |

- 풀 리퀘스트에서는 `Deploy`가 돌지 않습니다. 풀 리퀘스트에서는 `CI`와 `Images`가 각자 돌고, 비밀 값은 쓰이지 않습니다.
- `main`에서는 `CI`와 `Images`가 따로 돌지 않습니다. `Deploy` 안에서 한 번만 돕니다. 같은 검사를 두 번 돌리지 않으려고 이렇게 이었습니다.
- 한 번에 하나만 돕니다. 도는 중에 `main`에 또 합쳐지면 앞의 것이 끝난 뒤에 시작합니다. 기다리는 것이 둘 이상이면 가장 새것만 남고 나머지는 취소됩니다.
- 접속 키는 Environment `production`에 있고, `main`에서 돈 작업만 꺼내 쓸 수 있습니다.

### 서버에서 하는 일

GitHub Actions는 서버에 커밋 번호 하나만 보냅니다. 나머지는 서버의 [server/deploy.sh](server/deploy.sh)가 합니다.

1. 확인: 번호가 `main`에 있는 커밋인지, 서버에서 손으로 고친 파일이 없는지 봅니다.
2. 새 이미지 받기: 그 번호의 프론트엔드와 백엔드 이미지를 받습니다. 받지 못하면 여기서 멈추고, 바뀐 것은 없습니다.
3. 설정 파일 맞추기: 서버의 저장소(`~/konglog`)를 그 커밋으로 옮깁니다. `compose.yaml`과 `Caddyfile`이 따라옵니다.
4. 컨테이너 다시 띄우기: `.env`의 이미지 두 줄을 새 번호로 바꾸고 `docker compose up -d`를 돌립니다. 프론트엔드와 백엔드만 다시 만들어집니다. `Caddyfile`이 바뀌었으면 Caddy도 다시 켭니다.
5. 응답 확인: 서버 안에서 화면과 `/api/ping`을 불러, 답할 때까지 길게는 3분을 기다립니다.
6. 옛 이미지 지우기: 지금 쓰는 것과 바로 전 것만 남기고 더 옛 이미지를 지웁니다.

- DB는 다시 만들어지지 않습니다. DB 데이터와 인증서는 볼륨에 있고, 스크립트는 볼륨을 건드리지 않습니다.
- Caddy와 PostgreSQL의 이미지는 `compose.yaml`에서 버전을 바꿨을 때만 바뀝니다. 스크립트는 프론트엔드와 백엔드 이미지만 새로 받습니다.
- 테이블 변경은 새 백엔드가 뜨면서 Flyway가 합니다.
- 배포하는 동안 `/api`가 잠깐 끊깁니다. 내 컴퓨터(CPU 10개)에서는 5초쯤 502가 나왔습니다. 서버(CPU 2개)에서는 아직 재지 못했습니다. 서버를 다시 켰을 때 백엔드가 뜨는 데 30초쯤 걸렸으므로 그쯤으로 봅니다.
- 배포한 뒤 서버의 저장소는 브랜치가 아니라 커밋 하나를 가리킵니다(`git status`에 `HEAD detached at ...`로 나옵니다). 정상입니다. 지금 어느 커밋의 설정으로 떠 있는지가 그대로 보입니다.
- 스크립트를 고친 커밋은 그 다음 배포부터 새 스크립트로 돕니다. 배포를 시작할 때 서버에 있던 스크립트가 끝까지 돌기 때문입니다.

### 결과 보기

- 저장소의 "Actions"에서 `Deploy` 실행을 엽니다. "서버에 반영"의 "서버에서 새 이미지로 교체" 단계에 스크립트의 출력이 그대로 있습니다.
- 저장소 첫 화면 오른쪽의 "Deployments"에 `production`의 배포 기록이 쌓입니다.
- 실패하면 GitHub가 메일로 알립니다(GitHub 알림 설정의 기본값입니다).

### 실패했을 때

| 실패한 곳 | 서버의 상태 | 할 일 |
| --- | --- | --- |
| 검사, 이미지 | 그대로 | 기록을 보고 코드를 고쳐 다시 올립니다 |
| 서버 접속 (`Permission denied`, `Host key verification failed`, 시간 초과) | 그대로 | 접속 키와 서버의 공개 키가 맞는지 봅니다. [자동 배포](setup/04-auto-deploy.md)의 "걸리는 곳"에 있습니다 |
| `main에 없는 커밋이다`, `이미지를 받지 못했다`, `서버에서 고친 파일이 있다`, `다른 배포가 돌고 있다` | 그대로 | 메시지에 적힌 대로 합니다. 일시적인 문제였으면 "Actions"에서 "Re-run failed jobs"로 다시 돌립니다 |
| `설정이 맞지 않는다` | 컨테이너는 그대로, 설정 파일만 새 커밋 | 새로 필요한 환경 변수를 서버의 `.env`에 넣고 다시 돌립니다. 아래 "새 환경 변수가 필요할 때"에 있습니다 |
| `기다려도 답이 없다` | 새 이미지로 바뀌었지만 답하지 않음 | 서버에서 기록을 보고, 바로 고칠 수 없으면 아래대로 되돌립니다 |

서버에서 기록을 보는 명령입니다. 기록에 비밀 값이 섞여 있을 수 있으므로 다른 곳에 붙일 때는 먼저 읽어 봅니다.

```bash
cd ~/konglog
docker compose -f infra/server/compose.yaml ps
docker compose -f infra/server/compose.yaml logs --tail 100 backend
```

### 이전 이미지로 되돌리기

새로 올라간 것이 잘못됐을 때, 서버에서 배포 스크립트에 이전 번호를 넣어 손으로 돌립니다.

1. 되돌릴 번호를 찾습니다. 문제가 된 `Deploy` 실행의 "서버에서 새 이미지로 교체" 단계 첫 줄에 `지금 떠 있는 것: <번호>`로 적혀 있습니다. 그 배포가 바꾸기 전의 번호입니다.
2. 서버에 접속해서 돌립니다.
   ```bash
   ~/konglog/infra/server/deploy.sh <이전 번호 40자>
   ```
3. 끝에 `끝났다`가 나오고 표의 이미지가 이전 번호면 된 것입니다. 밖에서도 봅니다.
   ```bash
   curl -s https://konglog.my/api/ping
   ```

- 이미지만 되돌아갑니다. 설정 파일(`compose.yaml`, `Caddyfile`)은 새 커밋의 것 그대로입니다. 스크립트가 `설정 파일은 그대로 두고 이미지만 바꾼다`고 알려 줍니다. 설정 파일이 문제라면 고친 풀 리퀘스트를 올려 앞으로 고칩니다.
- DB의 테이블 변경은 되돌아가지 않습니다. 잘못된 배포에 테이블 변경이 들어 있었다면, 이전 백엔드가 바뀐 테이블에서 뜨는지는 변경 내용에 따라 다릅니다. 해 보지 못했습니다.
- 바로 전 이미지는 서버에 남아 있어서 다시 받지 않습니다. 더 옛 번호는 ghcr.io에서 다시 받습니다.
- 되돌린 뒤에 `main`에 무엇이든 합쳐지면 다시 최신으로 배포됩니다. 되돌리기는 급한 불을 끄는 것이고, 원인을 고치거나 문제의 변경을 되돌리는(revert) 풀 리퀘스트를 올려야 끝납니다.

### 새 환경 변수가 필요할 때

배포는 서버의 `.env`에서 이미지 두 줄만 바꿉니다. 다른 값은 사람이 넣습니다.

1. 풀 리퀘스트에서 `server/compose.yaml`과 `server/.env.example`에 이름을 추가합니다. 값은 적지 않습니다.
2. 합치기 전에 서버의 `~/konglog/infra/server/.env`에 값을 넣습니다. 쓰이지 않는 값이 먼저 들어가 있는 것은 문제가 없습니다.
3. 합칩니다.

순서가 바뀌어 값 없이 합쳐졌으면, 꼭 필요한 값으로 표시해 둔 것(`${이름:?...}`)은 배포가 `설정이 맞지 않는다`로 멈추고 돌던 것은 그대로 돕니다. 값을 넣고 "Re-run failed jobs"로 다시 돌립니다.

### 손으로 하는 방법

GitHub Actions를 쓸 수 없을 때는 서버에서 같은 스크립트를 돌립니다. 번호는 이미지가 올라간 `main`의 커밋이어야 합니다.

```bash
~/konglog/infra/server/deploy.sh <커밋 번호 40자>
```

스크립트도 쓸 수 없을 때는 명령을 하나씩 돌립니다. `~/konglog`에서 합니다.

```bash
cd ~/konglog
git fetch origin main
git checkout --detach <커밋 번호>
sed -i "s|^FRONTEND_IMAGE=.*|FRONTEND_IMAGE=ghcr.io/yshong1998/konglog-frontend:<커밋 번호>|" infra/server/.env
sed -i "s|^BACKEND_IMAGE=.*|BACKEND_IMAGE=ghcr.io/yshong1998/konglog-backend:<커밋 번호>|" infra/server/.env
docker compose -f infra/server/compose.yaml config -q
docker compose -f infra/server/compose.yaml up -d
docker compose -f infra/server/compose.yaml ps
curl -s https://konglog.my/api/ping
```

- `config`에는 꼭 `-q`를 붙입니다. 빼면 `.env`의 비밀번호가 화면에 나옵니다.
- `down -v`는 볼륨(DB 데이터, 인증서)까지 지우므로 쓰지 않습니다.

서버를 다시 켜면 네 가지가 저절로 다시 뜹니다. 따로 할 일이 없습니다. 2026-12-03에 다시 켜 봤을 때 화면은 20초쯤, `/api`는 35초쯤 끊겼습니다.

### 확인한 것과 확인하지 못한 것

2026-12-03 기준입니다.

| 무엇을 | 어디서 | 결과 |
| --- | --- | --- |
| 배포 스크립트: 이미지 바꾸기, 설정 파일 맞추기, Caddyfile이 바뀌었을 때, 같은 번호 다시, 되돌리기, 옛 이미지 지우기 | 내 컴퓨터 안에 서버와 같은 버전(Docker 29.10.1, Compose v5.8.0)으로 만든 시험 환경 | 됩니다 |
| 배포 스크립트가 멈춰야 할 때 멈추는지: 틀린 번호, `main`에 없는 커밋, 이미지가 없는 커밋, 손으로 고친 파일, 겹친 배포, 빠진 환경 변수, 답하지 않는 컨테이너 | 같은 시험 환경 | 멈추고, 메시지에 적힌 상태 그대로입니다 |
| 배포 전용 키로는 스크립트만 돌릴 수 있는지: 다른 명령, 명령 덧붙이기, 터미널 요청, 서버 공개 키가 다를 때 | 같은 시험 환경의 SSH 서버 | 모두 거절됩니다 |
| 풀 리퀘스트에서 `CI`와 `Images`가 전과 같이 도는지 | 이 변경의 풀 리퀘스트 | 풀 리퀘스트 본문에 적습니다 |
| `Deploy` 워크플로 전체 | GitHub Actions | 확인하지 못했습니다. `main`에 합쳐져야 처음 돕니다 |
| 서버에서 끊기는 시간, 배포에 걸리는 시간 | 서버 | 재지 못했습니다. 첫 자동 배포 뒤에 적습니다 |

시험 환경에서 `main`에 합쳐진 뒤의 커밋을 흉내 낼 때는, 그 번호의 이미지가 보관소에 없어서 받아 둔 이미지에 번호만 붙여 썼습니다. 진짜 번호(`9545018`, `e6b0638`)로 한 시험은 보관소에서 실제로 받았습니다.

## 서버를 처음부터 다시 만들 때

`setup/`의 문서를 번호 순서대로 따라 합니다. 콘솔 화면에서 손으로 한 일도 여기에 적습니다.

1. [AWS 계정과 도메인](setup/01-aws-account-and-domain.md)
2. [Lightsail 서버](setup/02-lightsail-server.md): 서버 만들기, 고정 IP, 방화벽, 스왑, Docker
3. [도메인 연결과 첫 배포](setup/03-domain-and-first-deploy.md): 도메인이 서버를 가리키게 하기, 환경 변수 파일, 처음 띄우기, 확인
4. [자동 배포](setup/04-auto-deploy.md): 배포 전용 접속 키, GitHub의 Environment와 비밀 값

## 비밀 값

이 저장소는 누구나 볼 수 있습니다. 비밀번호, 토큰, 접속 키, 서버 주소는 문서에 적지 않고, 어디에 넣는지만 적습니다.

| 값 | 두는 곳 |
| --- | --- |
| DB 계정과 비밀번호 | 서버의 `~/konglog/infra/server/.env` |
| 배포 전용 접속 키 | GitHub 저장소의 Environment `production`의 secret `DEPLOY_SSH_KEY` |

GitHub Actions의 기록도 누구나 볼 수 있습니다. 배포 스크립트는 비밀 값을 출력하지 않게 만들었습니다. 스크립트를 고칠 때도 `.env`의 내용이나 `docker compose config`의 결과를 출력하지 않습니다.
