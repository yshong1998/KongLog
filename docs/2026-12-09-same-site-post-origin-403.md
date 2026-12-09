---
title: "같은 사이트로 보낸 POST인데 403일 수 있다: 브라우저는 POST에 Origin을 항상 붙이고, 프록시 뒤의 서버는 자기 주소를 http로 안다"
date: 2026-12-09
stage: 3
type: 새로 배운 것
tags: [CORS, Origin, 프록시, Caddy, X-Forwarded-Proto, 로그인, curl]
status: 메모
related: 이슈 #85, 풀 리퀘스트 #88, 백엔드의 이슈 #70과 풀 리퀘스트 #77(9ed16dc), cowork/issue_85/front_req_003.md, frontend/next.config.ts, docs/2026-12-09-browser-calls-same-origin-api.md
---

## 한 줄 요약

브라우저는 같은 사이트로 보내는 `POST`에도 `Origin` 헤더를 붙인다. 서버가 프록시 뒤에 있어서 자기 주소를 `http://...`로 알고 있으면 `Origin: https://...`는 다른 사이트에서 온 요청으로 보이고, 허용 목록에 없으면 403이다. 로컬에서 헤더를 바꿔 가며 보내서 확인했고, 배포 환경에서는 아직 확인하지 못했다.

## 상황

3단계의 로그인 화면(#85). 브라우저가 지금 사이트의 `/api/auth/login`을 부르고, 그 요청이 백엔드로 넘어간다. 로컬은 Next.js가 넘겨주고, 배포 환경은 Caddy(사이트 맨 앞에서 요청을 나눠 주는 서버)가 넘겨준다. 이렇게 정한 이유는 `docs/2026-12-09-browser-calls-same-origin-api.md`에 있다.

백엔드는 #77 브랜치(`9ed16dc`)를 `./gradlew bootRun`으로 띄웠다. 이 실행에서는 `CORS_ALLOWED_ORIGINS`(브라우저에서 API를 직접 부를 수 있는 주소 목록)가 `http://localhost:3000`이다. 배포 환경의 기본값은 "없음"이라고 `backend/README.md`에 적혀 있다.

프론트엔드는 백엔드의 코드와 설정을 읽지 않는다. 아래는 모두 떠 있는 백엔드에 바깥에서 요청을 보내 본 결과다.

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

여기까지는 로컬의 불편함이다. `frontend/README.md`에 "`http://localhost:3000`으로 연다"고 적었다.

### 그러면 배포 환경은?

같은 사이트로 보내는 요청이라 `Origin`이 없을 줄 알았는데 아니다. 브라우저는 `GET`과 `HEAD`가 아닌 요청에는 같은 사이트로 보낼 때도 `Origin`을 붙인다. 브라우저의 표준 동작으로 알고 있는 것이고, 크롬의 개발자 도구에서 로그인 요청의 헤더를 열어 직접 본 것은 아니다. 글로 옮기기 전에 열어서 확인한다.

배포 환경에서 로그인 요청은 이런 모양으로 백엔드에 닿을 것이다. Caddy가 HTTPS를 받아 백엔드에는 HTTP로 넘긴다.

```
POST /api/auth/login
Host: konglog.my
Origin: https://konglog.my
X-Forwarded-Proto: https
X-Forwarded-Host: konglog.my
```

이 모양을 로컬 백엔드에 직접 보내 봤다.

| 보낸 헤더 | 응답 |
| --- | --- |
| 아무것도 바꾸지 않음 (`Origin` 없음) | 401 (통과) |
| `Host: konglog.my`, `Origin` 없음 | 401 (통과) |
| `Host: konglog.my`, `Origin: http://konglog.my` | 401 (통과) |
| `Host: konglog.my`, `Origin: https://konglog.my` | **403** |
| `Host: konglog.my`, `Origin: https://konglog.my`, `X-Forwarded-Proto: https`, `X-Forwarded-Host: konglog.my`, `X-Forwarded-For: 203.0.113.9` | **403** |

- 셋째와 넷째는 `Origin`의 `http`와 `https`만 다르다. 백엔드가 자기 주소를 `http://konglog.my`로 알고 있다는 뜻으로 읽었다.
- 다섯째가 Caddy가 넘기는 모양이다. `X-Forwarded-Proto: https`를 붙여도 같았다. 이 실행에서는 백엔드가 그 헤더를 보지 않는 것으로 보인다.

배포 환경에서 `CORS_ALLOWED_ORIGINS`가 비어 있고 백엔드가 `X-Forwarded-Proto`를 읽지 않는다면, 로그인 요청은 403이 된다. 로그인 화면은 토큰을 다시 받아 한 번 더 보내고, 또 403이면 "잠깐 문제가 생겼어요. 다시 시도해 주세요."를 보여 준다.

### 확인하지 못한 것

- 배포 환경에서는 보지 못했다. 배포용 설정이 `./gradlew bootRun`과 다를 수 있다.
- 403을 낸 것이 CORS 검사라는 것은 응답으로 확인한 것이 아니다. 401, 403의 본문은 모양이 같고 이유가 들어 있지 않다. `Origin`만 바꿨을 때 결과가 갈린 것으로 미루어 본 것이다.
- 백엔드가 어떤 방법으로 풀지는 정해지지 않았다. `cowork/issue_85/front_req_003.md`로 확인을 요청했다.

## 써 본 방법

토큰과 세션 쿠키를 받는다.

```bash
B=http://localhost:8080
curl -s -c jar.txt -b jar.txt $B/api/auth/csrf -o csrf.json
TOKEN=$(sed -E 's/.*"token":"([^"]+)".*/\1/' csrf.json)
SID=$(grep SESSION jar.txt | awk '{print $NF}')
```

같은 토큰과 쿠키로 헤더만 바꿔 보낸다.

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

기준이 되는 요청(아무것도 바꾸지 않은 것, `Origin`만 뺀 것)을 함께 보내지 않았다면 "전부 403이니 배포 환경에서는 무조건 막힌다"고 잘못 적을 뻔했다.

## 배운 점

- "같은 사이트면 `Origin`이 없다"는 `GET`에만 맞는 말이다. `POST`, `PUT`, `DELETE`에는 붙는다. 그래서 글을 읽는 `GET`만 있던 2단계까지는 드러나지 않았고, 로그인에서 처음 드러났다.
- 프록시 뒤의 서버는 브라우저가 본 주소(`https://konglog.my`)를 스스로 알 수 없다. 프록시가 `X-Forwarded-Proto`로 알려 주고, 서버가 그것을 읽게 설정돼 있어야 안다.
- 로컬은 HTTP끼리라서 이 차이가 생기지 않는다. 배포 환경에서만 나는 종류의 문제다. 로컬에서 미리 보려면 프록시가 넘기는 모양의 헤더를 직접 만들어 보내면 된다.
- 응답 코드 하나로 원인을 단정하지 않는다. 403은 CSRF 토큰이 틀려도, 관리자가 아니어도, 다른 주소에서 온 요청이어도 나온다. 한 가지만 바꾼 요청을 나란히 보내야 어느 쪽인지 알 수 있다.
- 헤더를 바꿔 보낼 때는 도구가 그 헤더에 맞춰 다른 것(쿠키)까지 바꾸는지 봐야 한다.

## 글로 쓸 때 강조할 것

- 헤더별 응답 표 두 개. 특히 `http`와 `https`만 다른 두 줄.
- 발견한 순서: 포트를 3100으로 바꿔 본 사소한 확인 → `Origin`이 그대로 넘어간다는 것 → 배포 환경에서는 `https`와 `http`가 어긋난다는 것.
- 잘못 잰 이야기. 기준 요청 없이 쟀다면 틀린 결론을 냈을 것이다.
- 이 글을 쓸 때는 백엔드가 어떻게 풀었는지와 배포 환경에서 실제로 어땠는지를 이어서 적는다. 지금은 비어 있다.
