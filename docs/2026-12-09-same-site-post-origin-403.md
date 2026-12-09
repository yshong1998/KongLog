---
title: "같은 사이트로 보낸 POST가 로컬 백엔드에서 403이었다: 배포에서도 막힌다고 읽었는데, 허용 목록이 있을 때만 나는 403이었다"
date: 2026-12-09
stage: 3
type: 새로 배운 것
tags: [CORS, Origin, 프록시, Caddy, X-Forwarded-Proto, 로그인, curl]
status: 메모
related: 이슈 #85, 풀 리퀘스트 #88, 백엔드의 이슈 #70과 풀 리퀘스트 #77(9ed16dc), cowork/issue_85/front_req_003.md(요청과 백엔드의 답), frontend/next.config.ts, docs/2026-12-09-browser-calls-same-origin-api.md
---

## 한 줄 요약

브라우저는 같은 사이트로 보내는 `POST`에도 `Origin` 헤더를 붙인다. 로컬 백엔드에 Caddy가 넘기는 모양의 요청(`Origin: https://konglog.my`)을 보냈더니 403이어서 배포 환경에서도 로그인이 막힌다고 읽었다. 백엔드가 배포와 같은 설정으로 띄워 보니 통과했다. 403은 허용 목록(`CORS_ALLOWED_ORIGINS`)이 **있을 때** 목록 밖의 주소를 거절하는 동작이었고, 배포 환경은 목록이 비어 있어서 거절하지 않는다. 실제 서버에서는 아직 보지 못했다.

## 상황

3단계의 로그인 화면(#85). 브라우저가 지금 사이트의 `/api/auth/login`을 부르고, 그 요청이 백엔드로 넘어간다. 로컬은 Next.js가 넘겨주고, 배포 환경은 Caddy(사이트 맨 앞에서 요청을 나눠 주는 서버)가 넘겨준다. 이렇게 정한 이유는 `docs/2026-12-09-browser-calls-same-origin-api.md`에 있다.

백엔드는 #77 브랜치(`9ed16dc`)를 `./gradlew bootRun`으로 띄웠다. 이 실행에서는 `CORS_ALLOWED_ORIGINS`(브라우저에서 API를 직접 부를 수 있는 주소 목록)가 `http://localhost:3000`이다. 배포 환경의 기본값은 "없음"이고, `backend/README.md`에는 "비어 있으면 어떤 주소도 허용하지 않습니다"라고 적혀 있었다.

프론트엔드는 백엔드의 코드와 설정을 읽지 않는다. 내가 본 것은 모두 떠 있는 백엔드에 바깥에서 요청을 보낸 결과다.

## 알게 된 것

### 처음 눈에 띈 것: 프론트의 포트를 바꾸면 로그인이 403

README에 "배포용 빌드를 3100 포트로 띄우는 예"가 있어서, 그 경우에도 로그인이 되는지 봤다. 프론트(3000)를 거쳐 `POST /api/auth/login`을 보내면서 `Origin`만 바꿨다. 본문은 없는 이메일이라 검사를 통과하면 401, 막히면 403이다.

| `Origin` | 응답 |
| --- | --- |
| `http://localhost:3000` | 401 (통과) |
| `http://localhost:3100` | 403 |
| `http://127.0.0.1:3000` | 403 |
| 없음 | 401 (통과) |

Next.js는 요청을 넘길 때 브라우저가 붙인 `Origin`을 그대로 넘긴다. 백엔드가 보기에는 `localhost:8080`으로 온 요청에 `Origin: http://localhost:3100`이 붙어 있으니 다른 주소에서 온 요청이고, 허용 목록에는 `http://localhost:3000`만 있다.

이것은 지금도 그대로다. `frontend/README.md`에 "`http://localhost:3000`으로 연다"고 적었다.

### 그러면 배포 환경은? (내가 본 것)

같은 사이트로 보내는 요청이라 `Origin`이 없을 줄 알았는데 아니다. 브라우저는 `GET`과 `HEAD`가 아닌 요청에는 같은 사이트로 보낼 때도 `Origin`을 붙인다. 브라우저의 표준 동작으로 알고 있는 것이고, 크롬의 개발자 도구에서 로그인 요청의 헤더를 열어 직접 본 것은 아니다. 글로 옮기기 전에 열어서 확인한다.

배포 환경에서 로그인 요청은 이런 모양으로 백엔드에 닿을 것이다. Caddy가 HTTPS를 받아 백엔드에는 HTTP로 넘긴다.

```
POST /api/auth/login
Host: konglog.my
Origin: https://konglog.my
X-Forwarded-Proto: https
X-Forwarded-Host: konglog.my
```

이 모양을 로컬 백엔드(`./gradlew bootRun`)에 직접 보내 봤다.

| 보낸 헤더 | 응답 |
| --- | --- |
| 아무것도 바꾸지 않음 (`Origin` 없음) | 401 (통과) |
| `Host: konglog.my`, `Origin` 없음 | 401 (통과) |
| `Host: konglog.my`, `Origin: http://konglog.my` | 401 (통과) |
| `Host: konglog.my`, `Origin: https://konglog.my` | **403** |
| `Host: konglog.my`, `Origin: https://konglog.my`, `X-Forwarded-Proto: https`, `X-Forwarded-Host: konglog.my`, `X-Forwarded-For: 203.0.113.9` | **403** |

- 셋째와 넷째는 `Origin`의 `http`와 `https`만 다르다. 백엔드가 자기 주소를 `http://konglog.my`로 알고 있다는 뜻으로 읽었다.
- 다섯째가 Caddy가 넘기는 모양이다. `X-Forwarded-Proto: https`를 붙여도 같았다. 백엔드가 그 헤더를 보지 않는 것으로 읽었다.

### 여기서 내린 결론 (틀렸다)

이렇게 이었다.

1. 백엔드는 자기 주소를 `http`로 안다. 그래서 `https://konglog.my`는 다른 주소다.
2. 배포 환경은 허용 목록이 비어 있다. README에 "비어 있으면 어떤 주소도 허용하지 않습니다"라고 적혀 있다.
3. 그러니 배포 환경에서는 로그인 `POST`가 403이다.

배포용 설정이 다를 수 있다는 단서를 붙여 백엔드에 확인을 요청했다(`cowork/issue_85/front_req_003.md`).

### 백엔드가 확인해 준 것

백엔드가 `main`(`4190e82`)을 배포할 때처럼 띄우고(`./gradlew bootJar`로 만든 jar를 `java -jar`로 실행, `CORS_ALLOWED_ORIGINS` 없음) 같은 요청을 보냈다. 아래 표의 오른쪽 칸은 백엔드가 `front_req_003.md` 맨 위에 적어 준 것이다. 내가 직접 돌려 본 것은 왼쪽 칸뿐이다.

| 보낸 헤더 | `./gradlew bootRun` (내가 본 것) | 배포와 같은 설정 (백엔드가 본 것) |
| --- | --- | --- |
| `Origin` 없음 | 401 (통과) | 401 (통과) |
| `Host: konglog.my`, `Origin` 없음 | 401 (통과) | 401 (통과) |
| `Host: konglog.my`, `Origin: http://konglog.my` | 401 (통과) | 401 (통과) |
| `Host: konglog.my`, `Origin: https://konglog.my` | 403 | **401 (통과)** |
| 위에 `X-Forwarded-Proto: https`, `X-Forwarded-Host`, `X-Forwarded-For`를 더함 | 403 | **401 (통과)** |

백엔드의 설명을 옮기면 이렇다.

- 403은 허용 목록이 **있을 때** 목록에 없는 주소를 거절하는 동작이다. `./gradlew bootRun`은 목록에 `http://localhost:3000`을 넣고 띄우니 그 밖의 주소가 거절된다.
- 배포 환경은 목록이 비어 있고, 그때는 CORS 규칙 자체를 등록하지 않는다. 등록된 규칙이 없으면 요청을 거절하지 않는다.
- README의 "비어 있으면 어떤 주소도 허용하지 않습니다"는 "다른 주소의 화면이 API를 부르는 것을 허락하는 응답 헤더를 붙이지 않는다"는 뜻이다. 서버가 요청을 403으로 막는다는 뜻이 아니다.
- 다른 사이트에서 온 요청을 막는 것은 CORS가 아니라 CSRF 토큰과 세션 쿠키의 `SameSite=Lax`다.
- 백엔드가 `X-Forwarded-Proto`를 읽지 않는다는 관찰은 맞다. 지금은 필요하지 않아서 그대로 둔다.

내 추론에서 1번은 맞았고 2번이 틀렸다. "허용 목록이 비어 있다"를 "모두 거절한다"로 읽었는데, 실제로는 "검사 자체를 하지 않는다"였다.

### 아직 확인하지 못한 것

- 실제 서버(`https://konglog.my`, Caddy 뒤)에서는 나도 백엔드도 보지 못했다. Caddy가 실제로 어떤 헤더를 넘기는지도 보지 않았다. #85의 끝나는 기준 "(배포 뒤) `konglog.my/login`에서 로그인이 돼요"에서 확인한다.
- 나중에 배포 환경에 허용 목록을 넣게 되면(다른 도메인의 화면이 API를 불러야 할 때) 위의 `./gradlew bootRun` 칸과 같은 상황이 된다. 그때는 `https://konglog.my`도 목록에 넣거나 백엔드가 `X-Forwarded-Proto`를 읽어야 할 것이다. 이것은 두 표를 보고 한 내 추측이고 확인한 것이 아니다.

## 써 본 방법

토큰과 세션 쿠키를 받는다.

```bash
B=http://localhost:8080
curl -s -c jar.txt -b jar.txt $B/api/auth/csrf -o csrf.json
TOKEN=$(sed -E 's/.*"token":"([^"]+)".*/\1/' csrf.json)
SID=$(grep SESSION jar.txt | awk '{print $NF}')
```

같은 토큰과 쿠키로 헤더만 바꿔 보낸다. 주석의 응답은 `./gradlew bootRun`에서 본 것이다.

```bash
post() {
  curl -s -o /dev/null -w "%{http_code}\n" \
    -H "Cookie: SESSION=$SID" \
    -H "Content-Type: application/json" -H "X-CSRF-TOKEN: $TOKEN" "$@" \
    -d '{"email":"nobody@example.com","password":"x"}' $B/api/auth/login
}

post                                                   # 401
post -H "Host: konglog.my"                             # 401
post -H "Host: konglog.my" -H "Origin: http://konglog.my"    # 401
post -H "Host: konglog.my" -H "Origin: https://konglog.my"   # 403
post -H "Host: konglog.my" -H "X-Forwarded-Proto: https" \
     -H "X-Forwarded-Host: konglog.my" -H "X-Forwarded-For: 203.0.113.9" \
     -H "Origin: https://konglog.my"                   # 403
```

### 한 번 잘못 잰 것

처음에는 쿠키를 `-b jar.txt`로 보냈다. 그랬더니 `Origin`이 없는 경우까지 전부 403이었다.

```
0. 기준: 아무것도 안 바꿈 -> 401
4. Host만 konglog.my, Origin 없음 -> 403
1. Caddy 모양 (Host konglog.my, X-Forwarded-Proto https, X-Forwarded-Host, Origin https://konglog.my) -> 403
2. X-Forwarded-* 없이 (Host konglog.my, Origin https://konglog.my) -> 403
3. Host konglog.my, Origin http://konglog.my -> 403
```

`Host`만 바꿨는데 403인 것이 이상해서 다시 봤다. `-H "Host: konglog.my"`를 주면 curl이 쿠키 파일에서 `localhost`의 쿠키를 꺼내 보내지 않는 것으로 보인다. 쿠키가 없으니 세션이 없고, 토큰이 맞지 않아 403이 된 것이다. `Origin`과는 상관없는 403이었다.

쿠키를 `-H "Cookie: SESSION=..."`로 직접 넣으니 위의 표가 나왔다. curl의 문서에서 이 동작을 찾아 확인하지는 않았다. 쿠키를 직접 넣었을 때 결과가 달라진 것으로 판단했다.

## 배운 점

- 한 설정에서 잰 것을 다른 설정의 결과로 옮기지 않는다. 요청의 헤더는 Caddy의 모양으로 맞췄지만 서버의 설정은 로컬 그대로였다. 배포 환경에서 달라지는 것은 요청과 설정 둘 다였다.
- 측정은 맞았고 해석이 틀렸다. 표의 숫자는 백엔드가 다시 잰 것과 같았다. 틀린 것은 "목록이 비어 있으면 더 엄격할 것이다"라는 빈칸 메우기였다.
- 문서의 한 문장으로 동작을 단정하지 않는다. "어떤 주소도 허용하지 않습니다"는 두 가지로 읽히는 문장이었다. 내가 직접 띄워 볼 수 없는 설정이라 요청 문서에 "배포용 설정은 모른다"고 적고 물었고, 그 단서가 맞았다.
- "같은 사이트면 `Origin`이 없다"는 `GET`에만 맞는 말이다. `POST`, `PUT`, `DELETE`에는 붙는다. 그래서 글을 읽는 `GET`만 있던 2단계까지는 드러나지 않았고, 로그인에서 처음 드러났다.
- 프록시 뒤의 서버는 브라우저가 본 주소(`https://konglog.my`)를 스스로 알 수 없다. 프록시가 `X-Forwarded-Proto`로 알려 주고, 서버가 그것을 읽게 설정돼 있어야 안다. 지금은 이 차이가 문제를 만들지 않지만, 허용 목록을 넣는 날에는 문제가 될 수 있다.
- 응답 코드 하나로 원인을 단정하지 않는다. 403은 CSRF 토큰이 틀려도, 관리자가 아니어도, 허용 목록 밖의 주소여도 나온다. 한 가지만 바꾼 요청을 나란히 보내야 어느 쪽인지 알 수 있다.
- 헤더를 바꿔 보낼 때는 도구가 그 헤더에 맞춰 다른 것(쿠키)까지 바꾸는지 봐야 한다.

## 글로 쓸 때 강조할 것

- 두 칸짜리 표. 같은 요청이 설정에 따라 403과 401로 갈린다.
- 틀린 결론에 이른 세 단계와, 그중 어느 단계가 틀렸는지.
- "허용 목록이 비어 있다"의 두 가지 뜻. CORS는 서버가 요청을 막는 장치가 아니라 브라우저에게 허락을 알려 주는 장치라는 것과 이어서 쓸 수 있다.
- 잘못 잰 이야기(쿠키가 빠져 전부 403). 기준 요청을 함께 보내서 알아챘다.
- 글을 쓸 때는 실제 서버에서 로그인해 본 결과를 이어서 적는다. 지금은 비어 있다.
