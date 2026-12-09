---
title: "검사는 모두 통과했는데 이미지로 띄우니 모든 화면이 500이었다: 최종 이미지에 없는 소스 파일을 실행 중에 읽고 있었다"
date: 2026-12-09
stage: 3
type: 문제 해결
tags: [Docker, Next.js, 이미지, 환경 변수, NEXT_PUBLIC, 공유용 이미지, GitHub Actions]
status: 메모
related: 이슈 #80, #69, 풀 리퀘스트 #82, #78, infra/docker/frontend.Dockerfile, .github/workflows/images.yml, .github/workflows/deploy.yml, cowork/issue_69/front_req_001.md
---

## 한 줄 요약

프론트엔드가 실행 중에 `src/app/globals.css`를 읽게 됐는데 최종 이미지에는 `src/`가 없어서, 풀 리퀘스트의 검사를 모두 통과한 코드가 이미지로 띄우면 모든 화면에서 500을 냈다. 합치기 전에 그 브랜치의 코드로 이미지를 만들어 띄워 봐서 찾았고, 읽는 파일을 이미지에 담아 고쳤다.

## 상황

3단계의 "검색 노출"(#69)에서 프론트엔드가 두 가지를 더했다.

1. 빌드할 때 읽는 환경 변수 `NEXT_PUBLIC_SITE_URL`(사이트 주소). 사이트맵, `robots.txt`, canonical 주소, 공유용 이미지 주소에 들어간다.
2. 서버가 직접 그리는 공유용 이미지. 그릴 때 `src/app/globals.css`와 글꼴 파일 세 개를 읽는다.

프론트엔드 세션이 풀 리퀘스트(#78)를 합치기 전에 `cowork/issue_69/front_req_001.md`로 인프라에 알렸다. 요청은 두 가지였다. 이미지를 만들 때 사이트 주소가 전달되게 할 것, 그 브랜치로 만든 이미지에서 `/opengraph-image`가 200과 PNG로 답하는지 볼 것.

요청 문서에는 이렇게 적혀 있었다.

> 파일이 이미지 안에 없으면: 화면은 그대로 열리고, 공유용 이미지 주소 두 가지(아래 3번)만 500으로 응답합니다.

인프라 쪽 예상도 비슷했다. `frontend.Dockerfile`의 마지막 단계가 `src/`를 담지 않으니, 글마다 그리는 공유용 이미지(`/posts/{슬러그}/opengraph-image`)만 500일 것으로 봤다. 둘 다 틀렸다.

## 겪은 것

`feat/69-seo-metadata`(47c7133)의 코드를 고치기 전 Dockerfile로 만들어 띄웠다.

```
500 text/html; charset=utf-8 27787B  /
200 text/plain 131B  /robots.txt
200 application/xml 2053B  /sitemap.xml
200 image/png 34881B  /opengraph-image
500  0B  /posts/why-i-built-this-blog/opengraph-image
500 text/html; charset=utf-8 21748B  /posts/why-i-built-this-blog
```

`/posts`, `/about`, `/tags/docker`도 500이었다. 열리는 화면이 하나도 없었다.

컨테이너 기록:

```
⨯ Error: ENOENT: no such file or directory, open '/app/src/app/globals.css'
    at async (.next/server/chunks/ssr/_1vqhen4s6dhkr._.js:1:34270) {
  errno: -2,
  code: 'ENOENT',
  syscall: 'open',
  path: '/app/src/app/globals.css',
  digest: '534944510'
}
```

500으로 답한 요청마다 같은 오류가 쌓였다.

`/opengraph-image`만 200이었던 것이 눈에 띈다. 이 주소는 빌드할 때 미리 만들어져서 실행 중에 파일을 읽지 않는다. 요청 문서가 확인해 달라고 한 주소가 바로 이것이었다. 이 주소만 봤다면 "200, 문제없음"으로 끝났을 것이다.

`robots.txt`와 사이트맵의 주소는 값을 넘기지 않았으니 `localhost`였다.

```
Sitemap: http://localhost:3000/sitemap.xml
```

### 이미 있던 문제도 하나 나왔다

비교하려고 지금 `main`의 이미지(`9545018`)를 같은 환경에 띄웠다. 화면은 모두 200이었는데 기록에 오류가 있었다.

```
⨯ Error: ENOENT: no such file or directory, open '/app/src/content/about.md'
    at async r (.next/server/chunks/ssr/[root-of-the-server]__0bh66hu8j--zb._.js:1:1752) {
  errno: -2,
  code: 'ENOENT',
  syscall: 'open',
  path: '/app/src/content/about.md',
  digest: '3218477699'
}
```

소개 화면(`/about`)을 요청하면 쌓였다. 응답은 200이고 본문에 소개 글도 들어 있었다. 실제 서버(`https://konglog.my/about`)도 200이었다. 화면이 열려서 아무도 모르고 있었다.

## 시도한 것

1. **고치기 전 상태부터 띄웠다.** 프론트엔드 브랜치를 임시 폴더에 펼치고(`git worktree add --detach <임시 폴더> origin/feat/69-seo-metadata`), 인프라 브랜치의 Dockerfile로 그 폴더를 빌드했다. 프론트엔드 브랜치에는 커밋하지 않았다.
2. **시험 환경을 따로 만들었다.** 모든 세션이 쓰는 로컬 DB를 건드리지 않으려고 네트워크, DB, 백엔드를 `issue80` 이름으로 따로 띄우고 `infra/local/seed.sql`의 테스트용 글 26개(게시 24, 초안 2)를 넣었다.
   ```bash
   docker network create issue80
   docker run -d --name issue80-db --network issue80 \
     -e POSTGRES_DB=konglog -e POSTGRES_USER=issue80 -e POSTGRES_PASSWORD=<시험용 값> postgres:18
   docker run -d --name issue80-backend --network issue80 \
     -e DB_URL=jdbc:postgresql://issue80-db:5432/konglog -e DB_USERNAME=issue80 -e DB_PASSWORD=<시험용 값> \
     ghcr.io/yshong1998/konglog-backend:9545018d64d40da3a416c002f411f8a3de9d3d29
   docker exec -i issue80-db psql -q -U issue80 -d konglog -v ON_ERROR_STOP=1 < infra/local/seed.sql
   docker run -d --name issue80-fe-before --network issue80 -p 127.0.0.1:13080:3000 \
     -e API_BASE_URL=http://issue80-backend:8080 konglog-frontend:issue80-before
   ```
3. **이미지 안에 무엇이 있는지 봤다.** `/app`에는 `next.config.ts`, `node_modules`, `package.json`, `public`뿐이고 `/app/src`는 없었다. 글꼴 파일 세 개는 `node_modules/@fontsource/` 아래에 있었다. 글꼴 패키지가 `dependencies`에 있어서 실행용 패키지를 받을 때 함께 들어온다.
4. **지금 `main`의 이미지와 비교했다.** 위의 `about.md` 오류가 여기서 나왔다.

## 원인

`frontend.Dockerfile`의 마지막 단계는 빌드 결과(`.next`), 실행용 패키지(`node_modules`), `public`만 담는다. 주석에도 "소스 코드는 들어가지 않는다"고 적어 두었다. Next.js는 코드를 `.next` 안에 묶어 넣으니 소스가 없어도 돈다.

그런데 코드가 `fs`로 직접 여는 파일은 묶이지 않는다. `path.join(process.cwd(), "src/app/globals.css")`처럼 실행 중에 경로를 만들어 여는 파일은 그 경로에 실제로 있어야 한다. 내 컴퓨터의 `npm run build` 뒤 `next start`는 프로젝트 폴더에서 도니까 `src/`가 그대로 있다. 이미지 안에서만 없다.

공유용 이미지를 그리는 데 쓰는 파일 하나가 없다고 왜 모든 화면이 500이 됐는지는 확인하지 못했다. 인프라 세션은 프론트엔드 코드를 읽어 추측하지 않기로 되어 있어서, 본 대로 프론트엔드에 알리기만 했다(`cowork/issue_69/front_req_001.md` 맨 위).

## 해결

### 실행 중에 읽는 파일을 이미지에 담았다

`infra/docker/frontend.Dockerfile`의 마지막 단계. 고치기 전:

```dockerfile
# 4단계: 실행에 필요한 것만 담는다. 소스 코드는 들어가지 않는다.
...
COPY --from=build --chown=node:node --exclude=cache /app/.next ./.next
```

고친 뒤:

```dockerfile
# 4단계: 실행에 필요한 것만 담는다. 소스 코드는 아래에 적은 파일만 들어간다.
...
COPY --from=build --chown=node:node --exclude=cache /app/.next ./.next
# 실행 중에 프론트엔드가 직접 읽는 소스 파일. 빌드 결과(.next)에 들어 있지 않아서 따로 담는다.
COPY --from=build /app/src/app/globals.css ./src/app/globals.css
COPY --from=build /app/src/content ./src/content
```

`src/` 전체를 담는 방법도 있었다. 파일이 늘어도 고칠 것이 없다. 그래도 읽는 파일만 적어 담았다. 이미지에 무엇이 왜 들어가는지가 파일에 남고, 실행 중에 읽는 파일이 생기면 미리 알리는 약속(`cowork/issue_60/infra_req_001.md`)이 이미 있기 때문이다. 대신 프론트엔드가 알리지 않고 파일을 더하면 같은 일이 또 난다. 아래 "배운 점"의 첫 번째가 그 구멍이다.

### 사이트 주소를 빌드할 때 넘겼다

`frontend.Dockerfile`의 빌드 단계에 한 줄.

```dockerfile
COPY . .
ARG NEXT_PUBLIC_SITE_URL
RUN mkdir -p public && npm run build
```

- `ARG`로 받은 값은 그 단계의 `RUN`에 환경 변수로 전달된다. `ENV`를 따로 쓰지 않아도 `npm run build`가 읽는다.
- `ARG`는 그 단계에서만 산다. 최종 이미지에서 `env | grep -c NEXT_PUBLIC`은 0이었다.
- `ARG`를 `COPY . .` 뒤에 두었다. 값이 바뀌어도 그 앞 단계의 캐시는 그대로 쓴다.

`.github/workflows/images.yml`은 값을 받아 프론트엔드에만 넘긴다.

```yaml
on:
  workflow_call:
    inputs:
      site_url:
        type: string
        default: ""
...
      matrix:
        include:
          - name: frontend
            title: 프론트엔드
            build-args: NEXT_PUBLIC_SITE_URL=${{ inputs.site_url }}
          - name: backend
            title: 백엔드
...
          build-args: ${{ matrix.build-args }}
```

`.github/workflows/deploy.yml`이 값을 정한다.

```yaml
    uses: ./.github/workflows/images.yml
    with:
      push: true
      site_url: https://konglog.my
```

풀 리퀘스트에서는 `inputs`가 비어 있어서 `NEXT_PUBLIC_SITE_URL=`(빈 값)이 넘어간다. 빈 값일 때와 아예 넘기지 않았을 때를 둘 다 만들어 봤고, 둘 다 `http://localhost:3000`이 들어갔다.

값을 둘 곳은 GitHub의 저장소 변수와 `deploy.yml` 가운데 `deploy.yml`을 골랐다. 처음에는 저장소 변수를 권했다가 바꿨다. 저장소 변수는 등록을 빠뜨려도 빌드가 성공하고 주소만 `localhost`로 나간다. 파일에 적으면 빠뜨릴 수가 없다. 도메인은 비밀이 아니고 `deploy.yml`에 이미 적혀 있다.

### 고친 뒤의 결과

`feat/69-seo-metadata`의 코드, 고친 Dockerfile, `--build-arg NEXT_PUBLIC_SITE_URL=https://konglog.my`.

```
200 text/html; charset=utf-8 45666B  /
200 text/html; charset=utf-8 51784B  /posts
200 text/html; charset=utf-8 32344B  /about
200 text/html; charset=utf-8 34568B  /posts/why-i-built-this-blog
200 text/plain 128B  /robots.txt
200 application/xml 1972B  /sitemap.xml
200 image/png 34881B  /opengraph-image
200 image/png 30104B  /posts/why-i-built-this-blog/opengraph-image
404  0B  /posts/no-such-post/opengraph-image
```

- `Sitemap: https://konglog.my/sitemap.xml`
- 사이트맵의 주소 27개(화면 3, 게시된 글 24)가 모두 `https://konglog.my/`로 시작했다. 초안 2개는 없었다.
- 글 상세의 `<link rel="canonical">`, `og:url`, `og:image`가 `https://konglog.my/...`였다.
- 게시된 글 24편의 공유용 이미지가 모두 200과 PNG였다. 초안의 공유용 이미지는 404였다.
- 기록에 `ENOENT`가 없었다. 지금 `main`의 코드를 고친 Dockerfile로 만든 이미지에서도 `about.md` 오류가 사라졌다.

### 수치

모두 내 컴퓨터(Docker 29.9.2)에서 잰 것이다. 서버에서는 재지 못했다.

| 무엇을 | 값 |
| --- | --- |
| 프론트엔드 이미지 빌드 (패키지 받는 단계는 캐시) | 15~18초 |
| 이미지 크기 | 1.09GB (고치기 전과 같다. 더한 파일이 작다) |
| 서버와 같은 상한(`--memory 384m`, `--max-old-space-size=256`)으로 띄운 직후 메모리 | 48MB |
| 홈과 글 목록을 한 번씩 연 뒤 | 58MB |
| 공유용 이미지 24편을 처음 그린 뒤 | 143MB (상한의 37%) |
| 공유용 이미지 24편을 처음 그리는 데 걸린 시간 | 2.2초 (한 편에 90ms쯤) |
| 한 번 그린 공유용 이미지를 다시 요청 | 0.019초 |
| 풀 리퀘스트 #82의 `Images / frontend` 검사 | 1분 7초 |

### 확인하지 못한 것

- `deploy.yml`이 `site_url`을 넘겨 배포용 이미지에 값이 들어가는 것. `main`에 합쳐져야 처음 돈다.
- 실제 서버의 `https://konglog.my/robots.txt`와 `/sitemap.xml`. #78이 합쳐져 배포된 뒤에 볼 수 있다.
- 서버(CPU 2개)에서 공유용 이미지를 그릴 때의 메모리와 시간.
- 고치지 않고 #78을 합쳤을 때 배포가 어떻게 끝났을지. 배포 스크립트는 컨테이너를 바꾼 뒤에 응답을 확인하므로, 블로그가 500인 채로 "기다려도 답이 없다"로 실패하고 손으로 되돌려야 했을 것으로 본다. 해 보지는 않았다.
- `globals.css` 하나가 없는데 모든 화면이 500이 된 이유.

## 배운 점

- **이미지가 만들어지는 것과 이미지가 뜨는 것은 다르다.** #78은 검사 네 개(`CI / 프론트엔드`, `CI / 백엔드`, `Images / frontend`, `Images / backend`)를 모두 통과한 상태였다. `Images` 검사는 이미지가 만들어지는지만 본다. 띄워서 응답을 보는 검사가 없으면 이번 같은 문제는 서버에 올라간 뒤에야 드러난다. 만든 이미지를 띄워 홈이 200인지 보는 단계를 `images.yml`에 넣을지는 따로 정할 일로 남겼다.
- **"내 컴퓨터에서 `next start`까지 확인했다"는 이미지 안의 동작을 말해 주지 않는다.** 프로젝트 폴더에서 돌리면 `src/`, `.env`, `node_modules` 전체가 다 있다. 이미지에는 골라 담은 것만 있다. 코드가 `process.cwd()`를 기준으로 파일을 직접 열면 이 차이가 드러난다.
- **확인해 달라는 주소만 보면 놓친다.** 요청은 `/opengraph-image`를 보라는 것이었고 그 주소는 200이었다. 빌드할 때 미리 만들어진 것이라서 그렇다. 무엇이 빌드할 때 만들어지고 무엇이 요청받을 때 만들어지는지를 따져서, 요청받을 때 그리는 주소와 평범한 화면을 함께 봐야 했다.
- **200으로 답해도 기록에는 오류가 쌓이고 있을 수 있다.** `about.md` 오류는 배포한 날부터 있었을 텐데 화면이 열려서 몰랐다. 새 이미지를 띄우면 응답 코드만 보지 말고 기록에서 `ENOENT`와 `⨯`를 찾아본다.
- **`NEXT_PUBLIC_`으로 시작하는 값은 서버의 환경 변수 파일로 넣을 수 없다.** 빌드할 때 코드에 굳는다. 이미지를 서버가 아닌 곳(GitHub Actions)에서 만들면, 값은 이미지를 만드는 곳에 있어야 한다. 빠뜨려도 빌드가 성공하는 값은 등록하는 방식보다 파일에 적는 쪽이 안전하다.
- **예상은 돌려 보기 전까지 예상이다.** 프론트엔드도 인프라도 "공유용 이미지 주소만 실패한다"고 봤고 둘 다 틀렸다. 고치기 전 상태를 먼저 띄워 봤기 때문에 얼마나 큰 문제인지 알았다. 바로 고치고 고친 것만 확인했다면 "원래 화면 전체가 죽는 문제였다"는 것은 기록에 남지 않았다.
- **시험 환경을 치울 때는 내가 만든 것만 이름으로 지운다.** 처음에 `docker volume prune -f`를 섞었다가 막혔다. 쓰지 않는 볼륨을 한꺼번에 지우는 명령이라 다른 작업의 것까지 대상이 된다. `docker rm -f -v <이름들>`로 내가 만든 컨테이너와 거기 딸린 볼륨만 지웠다.

## 글로 쓸 때 강조할 것

- 줄거리: "검사는 전부 초록색이었다 → 합치기 전에 이미지를 한 번 띄워 봤다 → 화면이 하나도 안 열렸다". 합쳤다면 블로그가 통째로 내려갔을 변경을, 세션끼리 미리 알리는 약속 하나와 띄워 보는 확인 하나로 막은 이야기다.
- 고치기 전의 응답 목록을 그대로 보여 준다. `/opengraph-image`만 200인 줄이 글의 반전이다. 확인해 달라고 한 바로 그 주소만 멀쩡했다.
- "빌드할 때 굳는 값"과 "띄울 때 읽는 값"의 차이를 `API_BASE_URL`과 `NEXT_PUBLIC_SITE_URL` 두 개로 나란히 설명한다. 어디에 넣어야 하는지가 왜 다른지.
- 멀티 스테이지 빌드(여러 단계로 나눠 마지막 단계에 필요한 것만 담는 방식)의 값과 대가. 이미지가 작고 깔끔해지지만, "필요한 것"의 목록을 사람이 관리하게 된다.
- 덤으로 찾은 `about.md` 오류. 200이라는 응답 코드가 가려 준 문제.
- 남은 질문: 이미지를 띄워 보는 검사를 자동으로 넣을 것인가. 넣는다면 백엔드 없이 프론트엔드만 띄워도 의미 있는 확인이 되는가.
