---
title: "2GB 서버에 네 가지를 손으로 처음 띄웠다: 이미지는 공개 보관소에서 받고, 비밀 값은 서버의 .env 하나에만 두었다"
date: 2026-12-03
stage: 2
type: 결정
tags: [배포, Docker Compose, ghcr, Caddy, HTTPS, 메모리, 환경 변수]
status: 메모
related: 이슈 #60, 풀 리퀘스트 #73, #74, infra/setup/03-domain-and-first-deploy.md, infra/README.md, .github/workflows/images.yml
---

## 한 줄 요약

GitHub Actions가 만든 이미지를 공개 보관소(ghcr.io)에 두고, 서버에서는 저장소를 받아 `.env`만 채운 뒤 `docker compose up -d`로 네 가지를 띄웠다. 인증서와 테이블은 손대지 않아도 만들어졌고, 컨테이너 메모리의 합은 상한의 46%였고, 서버를 다시 켜면 홈은 17초, `/api`는 33초 만에 돌아왔다.

## 상황

2단계(배포)의 7번째 일. 서버(#59), 이미지를 만드는 파일(#58), 서버용 Compose(#57)는 준비돼 있었고, 이것들을 실제 서버에 처음 올리는 차례였다. 자동 배포(#61)를 만들기 전에 손으로 한 번 해 봐야 무엇을 자동으로 바꿀지 알 수 있어서 손으로 했다.

서버 안의 명령은 사람이 직접 돌렸다. Claude 세션은 명령을 건네고, 출력을 받아 적고, 밖에서 `konglog.my`를 불러 확인했다.

정해야 했던 것은 세 가지다.

1. 서버에서 쓸 이미지를 어디서 만들어 어디에 둘지
2. 설정 파일(`compose.yaml`, `Caddyfile`)을 서버에 어떻게 둘지
3. 비밀 값(DB 계정과 비밀번호)을 어디에 둘지

## 선택지

### 이미지를 두는 곳

만드는 곳은 고민할 것이 없었다. 2GB 서버에서 빌드하면 메모리가 모자라서 GitHub Actions에서 만든다(기획에서 정한 것).

1. **GitHub의 이미지 보관소(ghcr.io), 공개**: 따로 가입할 것이 없다. 워크플로가 실행 때마다 받는 임시 토큰(`GITHUB_TOKEN`)으로 올려서 등록할 비밀 값이 없다. 서버는 로그인 없이 받는다.
2. **ghcr.io, 비공개**: 올리는 쪽은 같다. 받는 쪽인 서버에 토큰을 하나 둬야 한다. 서버에 둘 비밀 값이 하나 늘고, 그 토큰의 만료도 챙겨야 한다.
3. **다른 보관소(Docker Hub 등)**: 가입과 토큰이 따로 필요하다. GitHub Secrets에 등록할 값이 생긴다.

### 태그

1. **`latest`**: 서버의 `.env`를 고치지 않아도 된다. 대신 서버에 어느 커밋이 떠 있는지 알 수 없고, 이전 것으로 돌아갈 방법이 없다.
2. **커밋 번호 40자**: 배포할 때마다 번호를 넣어야 한다. 대신 떠 있는 것이 무엇인지 `docker compose ps`만 봐도 알고, 이전 번호를 넣으면 돌아간다.

### 설정 파일을 서버에 두는 방법

1. **저장소를 통째로 받기(`git clone`)**: 공개 저장소라 로그인이 필요 없다. 설정이 바뀌면 `git pull`로 맞춘다. 서버의 설정이 저장소와 같은지 `git status`로 본다. 쓰지 않는 소스 코드도 함께 받아진다.
2. **파일 두 개만 복사(`scp`)**: 서버에 필요한 것만 있다. 바뀔 때마다 다시 복사해야 하고, 서버의 파일이 저장소와 같은지 알기 어렵다.

### 비밀 값을 두는 곳

1. **서버의 `.env` 하나**: 서버에 접속해야 볼 수 있다. 사본이 없다.
2. **서버의 `.env` + 비밀번호 관리 앱에 사본**: 서버 밖에서도 볼 수 있다. 관리할 곳이 둘이 된다.
3. **GitHub Secrets에 두고 배포 때 서버로 넘기기**: 자동 배포가 있어야 한다. 지금은 없다.

## 고른 것과 이유

### 이미지: ghcr.io에 공개로, 태그는 커밋 번호

```
ghcr.io/yshong1998/konglog-frontend:<커밋 번호>
ghcr.io/yshong1998/konglog-backend:<커밋 번호>
```

- 이미지에는 공개 저장소의 코드로 만든 결과물만 들어 있다. 비밀 값은 띄울 때 환경 변수로 넣으므로 이미지에 없다. 공개여도 새는 것이 없다.
- 공개라서 서버에 둘 비밀 값이 하나 줄었다. 서버의 비밀 값은 DB 계정과 비밀번호뿐이다.
- 처음 올라간 이미지는 비공개였다. GitHub 화면에서 이미지마다 한 번씩 공개로 바꿨다.

공개로 바뀌었는지는 로그인하지 않은 채로 이미지 정보를 받아 확인했다. 두 이미지 모두 200.

```bash
for n in frontend backend; do
  T=$(curl -s "https://ghcr.io/token?scope=repository:yshong1998/konglog-$n:pull" | sed -E 's/.*"token":"([^"]+)".*/\1/')
  curl -s -o /dev/null -w "$n: %{http_code}\n" \
    -H "Authorization: Bearer $T" \
    -H "Accept: application/vnd.oci.image.index.v1+json, application/vnd.oci.image.manifest.v1+json" \
    "https://ghcr.io/v2/yshong1998/konglog-$n/manifests/9545018d64d40da3a416c002f411f8a3de9d3d29"
done
```

```
frontend: 200
backend: 200
```

### 설정 파일: 저장소를 `~/konglog`에 받기

```bash
git clone https://github.com/yshong1998/KongLog.git ~/konglog
```

"서버에서 손으로 바꾼 것은 저장소에도 똑같이 반영한다"는 규칙을 지키기 쉬운 쪽을 골랐다. 서버의 설정이 저장소에서 온 것이라 서버에만 있는 설정이 생기기 어렵다.

### 비밀 값: 서버의 `.env` 하나, 사본 없음

비밀번호는 서버에서 무작위로 만들어 파일에 바로 넣었다. 만드는 과정에서 화면에 나오지 않고, 대화에도 붙이지 않았다.

```bash
sed -i "s|^POSTGRES_PASSWORD=.*|POSTGRES_PASSWORD=$(openssl rand -hex 24)|" infra/server/.env
```

사본을 두지 않은 이유.

- DB 포트를 서버 밖에 열지 않았다. 이 비밀번호를 쓰는 것은 서버 안의 백엔드 컨테이너뿐이다.
- 서버가 통째로 사라지면 DB도 함께 사라진다. 옛 비밀번호는 쓸 곳이 없다. 그때는 새 비밀번호로 DB를 만들고 백업(#62)으로 데이터를 되살린다.

들어간 값은 비밀번호를 가린 채로 확인했다.

```bash
sed -E 's/^(POSTGRES_PASSWORD=).*/\1(가림)/' infra/server/.env | grep -v -e '^#' -e '^$'
```

## 서버에서 잰 값

### 메모리

내 컴퓨터에서 요청 240개(여덟 가지 주소에 30번씩, 한 번에 4개씩, 70초)를 보낸 뒤 서버에서 쟀다.

```
NAME                 MEM USAGE / LIMIT   MEM %     CPU %
konglog-caddy-1      17.24MiB / 128MiB   13.47%    0.85%
konglog-frontend-1   213.5MiB / 384MiB   55.60%    0.00%
konglog-backend-1    358.1MiB / 640MiB   55.95%    0.11%
konglog-db-1         65.78MiB / 256MiB   25.69%    0.00%
               total        used        free      shared  buff/cache   available
Mem:           1.9Gi       1.1Gi       126Mi        19Mi       851Mi       751Mi
Swap:          2.0Gi       6.1Mi       2.0Gi
```

| 이름 | 상한 | 내 컴퓨터(#57) | 서버 | 차이 |
| --- | --- | --- | --- | --- |
| `backend` | 640MB | 358MiB | 358.1MiB | 0 |
| `frontend` | 384MB | 141MiB | 213.5MiB | +72 |
| `db` | 256MB | 45MiB | 65.8MiB | +21 |
| `caddy` | 128MB | 29MiB | 17.2MiB | -12 |
| 합 | 1,408MB | 573MiB | 654.6MiB | +82 |

- 조건이 같지 않다. 내 컴퓨터는 CPU 10개에 테스트용 글 24개, 서버는 CPU 2개에 글 0개다.
- 백엔드는 두 곳에서 같았다. 힙, 메타스페이스, 코드 캐시에 각각 상한을 둔 것이 그대로 드러난 것으로 보인다(확인한 것은 아니다).
- 프론트엔드가 72MiB 많은 이유는 찾지 못했다.

서버가 쓰는 메모리의 변화.

| 때 | 쓰는 메모리 | 스왑 |
| --- | --- | --- |
| 아무것도 띄우지 않았을 때(#59) | 432MiB | 0 |
| 네 가지를 띄우고 22분 뒤 | 993MiB | 2.9MiB |
| 요청 240개를 보낸 뒤 | 1.1GiB | 6.1MiB |
| 다시 켜고 2분 뒤 | 878MiB | 0 |

### 다시 켰을 때 끊긴 시간

`sudo reboot`을 돌리는 동안 내 컴퓨터에서 3초마다 홈과 `/api/ping`을 불러, 응답이 바뀐 때만 적었다. 시각은 UTC.

```
06:15:05Z home=200 api=200
06:31:25Z home=000 api=000
06:31:42Z home=200 api=502
06:31:58Z home=200 api=200
```

- 홈은 17초, `/api`는 33초 만에 돌아왔다. 3초마다 불렀으니 실제로는 5초쯤 더 길 수 있다.
- 가운데 16초는 홈은 열리고 `/api`는 502다. Caddy와 Next.js는 바로 뜨고 Java는 늦게 뜬다.
- 다시 켠 뒤 `restarts=0`. 백엔드가 DB보다 먼저 떠서 죽었다 다시 뜨는 일은 없었다.

### 그 밖의 값

| 항목 | 값 |
| --- | --- |
| 이미지가 쓰는 디스크 | 2.404GB (시험용 이미지 하나 포함 5개) |
| 볼륨이 쓰는 디스크 | 66.1MB (글 없음) |
| 인증서 | Let's Encrypt, `notBefore=Dec  3 03:47:57 2026 GMT`, `notAfter=Mar  3 03:47:56 2027 GMT` |
| 응답 시간(한국에서, 매번 새로 접속) | 가장 빠른 것 0.82초, 중간값 1.16초, 95번째 백분위 1.27초, 가장 느린 것 1.31초 |
| 더 든 요금 | 없음 |

## 하다가 걸린 곳

### 다른 폴더에서 명령을 돌렸다

```
ubuntu@...:~/konglog/infra/server$ chmod 600 infra/server/.env
chmod: cannot access 'infra/server/.env': No such file or directory
ubuntu@...:~/konglog/infra/server$ cd ../../../
ubuntu@...:~$ chmod 600 infra/server/.env
chmod: cannot access 'infra/server/.env': No such file or directory
```

건넨 명령의 경로는 `~/konglog`에서 돌릴 때만 맞다. 처음에는 두 칸 아래에, 다음에는 한 칸 위에 있었다. 명령을 건넬 때 "어디서 돌리는지"를 맨 앞에 적지 않은 탓이다. 문서에는 `cd ~/konglog`를 먼저 넣고, 프롬프트가 어떻게 보여야 하는지도 적었다.

### 여러 줄 명령이 한 줄씩 실행됐다

처음에 건넨 명령.

```bash
TAG=9545018d64d40da3a416c002f411f8a3de9d3d29
DB_USER=<계정 이름>
sed -i \
  -e "s|^SITE_DOMAIN=.*|SITE_DOMAIN=konglog.my|" \
  -e "s|^FRONTEND_IMAGE=.*|FRONTEND_IMAGE=ghcr.io/yshong1998/konglog-frontend:$TAG|" \
  -e "s|^BACKEND_IMAGE=.*|BACKEND_IMAGE=ghcr.io/yshong1998/konglog-backend:$TAG|" \
  -e "s|^POSTGRES_USER=.*|POSTGRES_USER=$DB_USER|" \
  -e "s|^POSTGRES_PASSWORD=.*|POSTGRES_PASSWORD=$(openssl rand -hex 24)|" \
  infra/server/.env
```

터미널에 붙여 넣자 줄마다 따로 실행됐다. 그때의 오류 메시지는 받아 두지 못했다. 원인도 확인하지 못했다(`\` 뒤에 빈칸이 붙었거나, 터미널이 줄바꿈을 다르게 넘겼을 수 있다).

바꾼 것. 한 줄이 그 자체로 완결된 명령이 되게 다섯 줄로 나눴다.

```bash
sed -i "s|^SITE_DOMAIN=.*|SITE_DOMAIN=konglog.my|" infra/server/.env
sed -i "s|^FRONTEND_IMAGE=.*|FRONTEND_IMAGE=ghcr.io/yshong1998/konglog-frontend:<커밋 번호>|" infra/server/.env
sed -i "s|^BACKEND_IMAGE=.*|BACKEND_IMAGE=ghcr.io/yshong1998/konglog-backend:<커밋 번호>|" infra/server/.env
sed -i "s|^POSTGRES_USER=.*|POSTGRES_USER=<계정 이름>|" infra/server/.env
sed -i "s|^POSTGRES_PASSWORD=.*|POSTGRES_PASSWORD=$(openssl rand -hex 24)|" infra/server/.env
```

- 줄을 통째로 새 값으로 바꾸는 명령이라, 앞에서 일부가 실행됐더라도 다시 돌리면 결과가 같다. 그래서 "어디까지 됐는지"를 따지지 않고 처음부터 다시 돌릴 수 있었다.
- 변수(`$TAG`, `$DB_USER`)도 뺐다. 변수를 정한 줄과 쓰는 줄이 떨어지면 한쪽만 실행됐을 때 빈 값이 들어간다.

### `.env`를 `sudo vi`로 열었다

`sudo`는 필요 없었다. 파일 주인이 접속한 계정이다. `sudo`로 새 파일을 만들면 주인이 `root`가 되어 `docker compose`가 읽지 못한다. 이번에는 그렇게 되지 않았다.

## 예상과 달랐던 것

- **인증서와 테이블**: 따로 한 일이 없다. `up -d` 한 번에 Caddy가 인증서를 받고 Flyway가 테이블을 만들었다. 도메인이 서버를 가리키고 80과 443이 열려 있으면 된다.
- **다시 켜는 시간**: 1~2분을 예상했는데 홈은 17초였다.
- **502가 보이는 구간**: 다시 켤 때 백엔드가 뜨기 전 16초 동안 `/api`가 502다. 자동 배포로 백엔드를 바꿀 때도 같은 구간이 생길 것이다.
- **프론트엔드 메모리**: 백엔드보다 차이가 클 줄은 몰랐다.

## 감수한 것

- **DB 비밀번호의 사본이 없다.** 서버에서 `.env`를 지우면 다시 알 수 없고, 백엔드가 DB에 접속하지 못한다.
- **서버 DB를 내 컴퓨터의 도구로 볼 수 없다.** DB 포트를 서버 자신에게도 열지 않았다. 서버에 접속해 컨테이너 안의 `psql`로 본다. 도구로 보려면 포트를 `127.0.0.1`에만 열고 SSH 터널을 써야 하는데, 구성을 바꾸는 일이라 하지 않았다.
- **서버에 쓰지 않는 소스 코드가 있다.**
- **이미지가 쌓인다.** `main`에 합쳐질 때마다 보관소에 두 개씩 늘고, 서버 디스크에도 받은 만큼 남는다. 지우는 규칙은 아직 없다. 디스크는 58GB 중 이미지가 2.4GB다.
- **배포할 때마다 `.env`의 번호를 손으로 바꿔야 한다.** #61에서 자동으로 바꾼다.

아직 확인하지 않은 것.

- 돌고 있는 것을 새 이미지로 바꾸는 순서. `main`에 새 이미지가 없어서 해 보지 못했다
- HTTP/2와 HTTP/3로 열리는지. 확인에 쓴 `curl`이 HTTP/1.1만 지원했다
- 인증서가 저절로 갱신되는지
- 메모리가 실제로 모자랄 때의 동작. 스왑은 6.1MiB까지만 썼다

## 지난 노트에서 미뤄 둔 것

[2026-11-26-lightsail-server-swap.md](2026-11-26-lightsail-server-swap.md)의 "아직 확인하지 않은 것" 중 두 가지를 확인했다.

- 443이 밖에서 열린다. `https://konglog.my`가 200으로 열렸다.
- 네 가지를 띄운 상태에서 스왑은 거의 쓰지 않는다(0~6.1MiB).

## 배운 점

- 사람에게 건네는 명령은 한 줄이 명령 하나여야 한다. 여러 줄로 이은 명령은 붙여 넣는 환경에 따라 깨진다.
- 다시 돌려도 결과가 같은 명령으로 만들면, 중간에 깨졌을 때 처음부터 다시 돌리면 된다.
- 명령에는 "어디서 돌리는지"가 들어 있어야 한다.
- 비밀 값은 만들 때부터 화면을 거치지 않게 할 수 있다. 만드는 명령의 출력을 파일에 바로 넣으면 된다.
- 받는 쪽에 비밀 값을 두지 않아도 되는 구성을 먼저 찾는다. 이미지를 공개로 두니 서버의 토큰 하나가 없어졌다.
- 내 컴퓨터에서 잰 값은 서버에서 다시 재야 한다. 백엔드는 같았고 프론트엔드는 1.5배였다.

## 글로 쓸 때 강조할 것

- "손으로 한 번 해 보고 자동으로 바꾼다"는 순서. 손으로 해 보니 자동화할 것이 `.env`의 번호 두 줄을 바꾸고 `pull`과 `up -d`를 돌리는 일이라는 것이 드러났다.
- 서버에 둔 비밀 값이 DB 계정 하나뿐이라는 것과, 그렇게 되게 고른 것들(공개 이미지, 공개 저장소, 밖에 열지 않은 DB 포트).
- 메모리 표: 상한, 내 컴퓨터, 서버를 나란히.
- 다시 켤 때의 기록 네 줄. 17초와 33초, 그 사이의 502.
- 여러 줄 명령이 깨진 일과 한 줄짜리로 바꾼 것. 고치기 전과 후가 있다.
