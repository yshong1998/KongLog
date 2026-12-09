---
title: "같은 세션으로 요청 두 개가 동시에 오자 한쪽이 500이었다: 세션에 값을 '처음' 넣는 요청을 하나로 줄이기"
date: 2026-12-09
stage: 3
type: 문제 해결
tags: [Spring Session JDBC, Spring Security, CSRF, 세션, 동시 요청, PostgreSQL]
status: 메모
related: 이슈 #70, 풀 리퀘스트 #77(7d355d5, 9ed16dc), backend/src/main/java/my/konglog/auth/AuthController.java, backend/src/test/java/my/konglog/auth/AuthApiTest.java, cowork/issue_70/back_req_003.md
---

## 한 줄 요약

세션을 DB에 두면(Spring Session JDBC) 같은 세션의 요청 두 개가 같은 이름의 값을 동시에 처음 넣을 때 늦은 쪽이 기본 키 중복으로 500이 된다. 라이브러리의 "있으면 덮어쓰기" 설정은 500만 없애고 쓸 수 없는 토큰과 쿠키를 남겼다. 값을 처음 넣는 요청이 하나뿐이게 순서를 바꿔서 고쳤다.

## 상황

#70에서 세션 로그인을 만들었다. 세션은 DB에 저장하고, CSRF 토큰(다른 사이트가 로그인한 사람의 브라우저로 몰래 보내는 요청을 막는 값)도 세션에 둔다. 프론트는 `GET /api/auth/csrf`로 토큰을 받아 헤더에 넣어 보낸다.

풀 리퀘스트 #77을 합치기 전에 검토했다(2026-12-09). 자동 코드 검토가 "돌려 보지 않고 추론한 것"이라며 아래를 지적했다. 테스트 165개는 모두 통과하고 있었다.

> 로그인하면 CSRF 토큰이 지워진다. 그 뒤 같은 세션으로 `GET /api/auth/csrf`가 동시에 두 번 오면 둘 다 토큰을 만들어 같은 줄을 넣으려 하고, 늦은 쪽이 500이 된다.

## 겪은 것

### 1. 로그인 직후 CSRF 토큰을 동시에 받기

임시 테스트를 써서 실제로 보냈다. 로그인한 뒤 같은 세션 쿠키로 `GET /api/auth/csrf`를 동시에 보내는 것을 10번 반복했다.

| 동시에 보낸 수 | 결과 (10번 모두 같음) |
| --- | --- |
| 8 | 200이 1개, 500이 7개 |
| 2 | 200이 1개, 500이 1개 |

```
round 1 login=200 csrf=[200, 500, 500, 500, 500, 500, 500, 500]
round 2 login=200 csrf=[500, 500, 500, 500, 500, 500, 500, 200]
round 3 login=200 csrf=[500, 500, 500, 200, 500, 500, 500, 500]
```

서버 기록에서 해당하는 줄만 뽑은 것(SQL의 나머지 줄은 빠져 있다):

```
ERROR 24496 --- [konglog-backend] [o-auto-1-exec-4] o.a.c.c.C.[.[.[/].[dispatcherServlet]    : Servlet.service() for servlet [dispatcherServlet] in context with path [] threw exception
org.springframework.dao.DuplicateKeyException: PreparedStatementCallback; SQL [INSERT INTO SPRING_SESSION_ATTRIBUTES (SESSION_PRIMARY_ID, ATTRIBUTE_NAME, ATTRIBUTE_BYTES)
]; ERROR: duplicate key value violates unique constraint "spring_session_attributes_pk"
Caused by: org.postgresql.util.PSQLException: ERROR: duplicate key value violates unique constraint "spring_session_attributes_pk"
```

500의 본문은 다른 오류 응답과 모양이 달랐다. 다른 오류는 JSON(`{"timestamp":...,"status":...}`)인데 이것은 톰캣의 HTML이었다.

```
<!doctype html><html lang="en"><head><title>HTTP Status 500 – Internal Server Error</title>...
```

성공한 쪽의 토큰은 정상으로 쓸 수 있었다.

### 2. 로그인 요청을 동시에 두 번 보내기

1번을 고치다가 같은 종류가 하나 더 있는지 보려고 해 봤다. 같은 세션 쿠키와 같은 CSRF 토큰으로 `POST /api/auth/login`을 동시에 두 번 보냈다. 로그인 버튼을 빠르게 두 번 누른 경우다.

| 요청 | 응답 | 그 응답의 쿠키로 `GET /api/auth/me` |
| --- | --- | --- |
| 먼저 처리된 쪽 | 200, `Set-Cookie: SESSION=...` | 200 |
| 늦게 처리된 쪽 | 500, 쿠키 없음 | |

로그인 자체는 됐다. 화면이 500을 보고 "실패"로 알리면 실제로는 로그인된 상태인데 실패했다고 보여 주게 된다.

## 원인

`SPRING_SESSION_ATTRIBUTES` 테이블은 세션에 담긴 값 하나가 한 줄이고, 기본 키가 `(SESSION_PRIMARY_ID, ATTRIBUTE_NAME)`이다. 같은 세션에 같은 이름의 줄은 하나만 있을 수 있다.

기록에 남은 SQL은 `INSERT`였다. 요청 두 개가 모두 "이 세션에는 아직 이 값이 없다"고 보고 각자 `INSERT`를 보내면, 늦은 쪽이 기본 키 중복으로 실패한다.

이 프로젝트에서 세션에 값을 처음 넣는 곳은 두 군데였고, 위의 두 경우가 각각 여기에 해당한다.

| 값 | 처음 넣는 때 | 겹친 이유 |
| --- | --- | --- |
| CSRF 토큰 | 세션에 토큰이 없을 때 누가 토큰을 받으러 오면 | 로그인이 예전 토큰을 지우기만 하고, 새 토큰은 다음에 받으러 올 때 만들었다 |
| 로그인 정보 (`SPRING_SECURITY_CONTEXT`) | 로그인할 때 | 로그인이 세션은 그대로 두고 번호만 바꿨다. 두 요청이 같은 세션에 넣었다 |

겹치지 않는 경우: 세션 쿠키 없이 처음 오는 요청들은 요청마다 새 세션을 만들기 때문에 서로 다른 세션에 넣는다.

확인하지 않은 것:

- Spring Session의 소스를 열어 보지는 않았다. "요청을 시작할 때 세션을 읽어 두고, 끝날 때 새 값은 `INSERT`로 쓴다"는 것은 기록의 SQL과 결과를 보고 설명한 것이다.
- 500의 본문이 HTML인 것은 실패하는 때가 컨트롤러가 끝난 뒤(세션을 저장할 때)라서라고 짐작한다. 확인하지 않았다.

## 시도한 것

### "있으면 덮어쓰기" 설정: 500은 없어졌지만 쓰지 않았다

Spring Session에 PostgreSQL용으로 `INSERT`를 "있으면 덮어쓰기"로 바꿔 주는 설정이 있다. 검토가 권한 방법도 이것이었다. 빈 하나를 등록하면 된다.

```java
@Bean
PostgreSqlJdbcIndexedSessionRepositoryCustomizer sessionRepositoryCustomizer() {
    return new PostgreSqlJdbcIndexedSessionRepositoryCustomizer();
}
```

이 설정만 넣고 두 경우를 다시 보냈다.

**CSRF 토큰 동시에 받기** (동시 2개, 10번씩 두 차례. 20번 모두 같음): 둘 다 200이지만, 받은 토큰 둘 중 하나는 쓸 수 없었다. 받은 토큰 각각으로 `POST /api/admin/posts`를 보냈다. 404는 CSRF 검사를 통과한 것이고(관리자 API가 아직 없다), 403은 토큰이 거부된 것이다.

```
round 1 csrf=[200, 200] postWithEachToken=[403, 404]
round 2 csrf=[200, 200] postWithEachToken=[404, 403]
round 3 csrf=[200, 200] postWithEachToken=[403, 404]
```

늦게 저장된 토큰이 먼저 저장된 토큰을 덮어썼기 때문이다. 먼저 받은 쪽은 200을 받고도 쓸 수 없는 토큰을 들고 있다.

**로그인 동시에 두 번** (3번 모두 같음): 둘 다 200이지만 두 응답이 서로 다른 세션 쿠키를 내려줬고, 그중 하나는 쓸 수 없는 쿠키였다.

```
200 me=401 cookie=[SESSION=YzVh...
200 me=200 cookie=[SESSION=MzMw...
```

브라우저는 나중에 받은 응답의 쿠키를 갖는다. 그것이 쓸 수 없는 쪽이면 로그인에 성공했다는 응답을 받고도 로그인되지 않은 상태가 된다. 500보다 낫다고 할 수 없어서 뺐다.

### 서버에서 요청을 한 줄로 세우기: 해 보지 않았다

컨트롤러 안에서 세션마다 줄을 세워도 막지 못한다고 판단했다. 세션은 컨트롤러에 들어오기 전에 이미 읽혀 있고, 컨트롤러가 끝난 뒤에 저장된다. 돌려 보지는 않았다.

## 해결

두 경우 모두 "같은 세션에 같은 값을 처음 넣는 요청"이 하나뿐이게 바꿨다.

### 1. 로그인할 때 새 CSRF 토큰을 바로 만든다 (`7d355d5`)

로그인 뒤의 요청들은 이미 있는 토큰을 읽기만 한다.

```java
sessionAuthenticationStrategy.onAuthentication(authentication, request, response);
// 새로 넣은 줄
csrfTokenRepository.saveToken(csrfTokenRepository.generateToken(request), request, response);
```

### 2. 로그인할 때 세션을 새로 만든다 (`9ed16dc`)

고치기 전: 세션은 그대로 두고 번호만 바꾼다. 로그인 전의 CSRF 토큰은 따로 지운다.

```java
this.sessionAuthenticationStrategy = new CompositeSessionAuthenticationStrategy(List.of(
        new ChangeSessionIdAuthenticationStrategy(), new CsrfAuthenticationStrategy(csrfTokenRepository)));
```

고친 뒤: 예전 세션을 버리고 새 세션을 만든다. 로그인 전의 CSRF 토큰은 예전 세션과 함께 없어진다.

```java
private static SessionAuthenticationStrategy newSessionOnLogin() {
    SessionFixationProtectionStrategy strategy = new SessionFixationProtectionStrategy();
    // 로그인 전의 세션에 있던 값은 새 세션으로 옮기지 않는다.
    strategy.setMigrateSessionAttributes(false);
    return strategy;
}
```

동시에 온 두 요청이 각자 새 세션을 만들어 거기에 넣으므로 겹치지 않는다. 고친 뒤에 같은 것을 5번 보낸 결과(5번 모두 같음):

```
round 1: [login=200 me=200 postWithToken=404] [login=200 me=200 postWithToken=404] oldCookieMe=401 sessions=2
```

- 둘 다 200이고, 어느 쪽 쿠키로도 로그인된 상태다.
- 로그인한 뒤 토큰을 받아 보낸 요청이 둘 다 CSRF 검사를 통과한다.
- 로그인 전의 쿠키로는 들어올 수 없다(401). 로그인 전의 번호를 아는 사람이 로그인된 세션을 쓰지 못하게 하는 것은 전과 같다.
- 서버 기록에 오류가 없다.

### 테스트

`AuthApiTest`에 두 개를 더했다. 같은 쿠키로 같은 요청을 `HttpClient.sendAsync`로 동시에 보낸다. 고치기 전의 코드에서 둘 다 실패했다.

| 테스트 | 고치기 전의 실패 메시지 |
| --- | --- |
| `로그인_직후_CSRF_토큰을_동시에_받아도_모두_쓸_수_있다` | `Expecting ArrayList: [200, 500, 500, 500] to contain only: [200]` |
| `같은_세션으로_로그인을_동시에_보내도_둘_다_로그인된다` | `Expecting ArrayList: [200, 500] to contain only: [200]` |

고친 뒤 `./gradlew test`는 167개 모두 통과했다. 동시 요청 테스트라 로그인 테스트만 세 번씩 더 돌렸고 모두 통과했다.

### 감수한 것

- 로그인을 동시에 두 번 하면 세션이 둘 생긴다. 브라우저는 하나의 쿠키만 갖고, 나머지 하나는 14일 뒤 만료될 때까지 DB에 남는다.
- 그래서 프론트에도 로그인 요청을 보내는 동안 다시 보내지 않게 해 달라고 요청했다(`cowork/issue_70/back_req_003.md`).

### 확인하지 못한 것

- 실제 브라우저에서 버튼을 두 번 눌러 보지 못했다. 로그인 화면이 아직 없다.
- 배포 환경에서 해 보지 못했다.

## 배운 점

- 세션을 DB에 두면 "같은 세션으로 동시에 온 요청"이 DB의 제약에 걸릴 수 있다. 테스트가 요청을 하나씩 순서대로 보내는 동안에는 드러나지 않는다. 165개가 통과하던 코드였다.
- 오류를 없애는 설정이 문제를 없애는 것은 아니었다. "있으면 덮어쓰기"는 500을 "200을 받았는데 쓸 수 없는 토큰과 쿠키"로 바꿨다. 눈에 보이는 실패가 보이지 않는 실패가 된다.
- 설정을 넣은 뒤에 "500이 안 난다"까지만 봤다면 통과시켰을 것이다. 받은 토큰과 쿠키를 실제로 써 보는 단계가 있어서 알았다.
- "돌려 보지 않고 추론했다"는 지적은 돌려 보면 사실인지 바로 알 수 있었다. 10번 중 10번 재현됐다. 그리고 지적이 맞았어도 함께 권한 해결책은 맞지 않았다.
- 고친 두 방법의 공통점은 충돌을 처리하는 것이 아니라 충돌이 생길 자리를 없앤 것이다. 값을 미리 만들어 두거나(토큰), 요청마다 따로 쓸 곳을 주었다(새 세션).

## 글로 쓸 때 강조할 것

- 표 두 개의 대비: 고치기 전 `[200, 500]`, 덮어쓰기 설정 `[200, 200]`이지만 `[403, 404]`, 고친 뒤 `[404, 404]`.
- 세션을 메모리가 아니라 DB에 두기로 한 결정(재배포해도 로그인 유지)이 이 문제의 출발점이라는 것.
- 동시 요청을 테스트로 남기는 방법. 고치기 전에 매번 재현되는 경우여야 테스트로 쓸 수 있다.
- 서버에서 막은 뒤에도 프론트의 가드를 그대로 요청한 이유.
