---
title: "초안 API의 토큰 인증을 세션 로그인과 다른 보안 설정으로 나눈 이유"
date: 2026-12-09
stage: 3
type: 결정
tags: [Spring Security, SecurityFilterChain, 토큰 인증, 세션 쿠키, CSRF, 초안 API]
status: 메모
related: 이슈 #72, 풀 리퀘스트 #102(ede062b, 7942c22), backend/src/main/java/my/konglog/auth/DraftApiSecurityConfig.java, backend/src/main/java/my/konglog/auth/DraftTokenFilter.java, backend/src/main/java/my/konglog/auth/DraftApiProperties.java, backend/src/main/java/my/konglog/auth/SecurityConfig.java, backend/src/main/java/my/konglog/post/DraftService.java, docs/2026-12-09-session-login-without-form-login.md, docs/2026-12-09-version-check-needs-row-lock.md
---

## 한 줄 요약

초안 API(`/api/drafts`)는 세션 로그인과 다른 `SecurityFilterChain`(주소별 보안 설정 묶음)으로 나눴다. 그 묶음은 쿠키를 읽지 않고 토큰만 본다. 그래서 "관리자 쿠키로 초안 API 부르기"와 "초안 토큰으로 관리자 주소 부르기"가 둘 다 설정의 구조에서 막힌다.

## 상황

#72에서 초안 API를 만들었다. 개발 작업을 하던 AI가 글을 초안으로 올리는 API다. 조건은 이랬다.

- 인증은 서버 설정값(환경 변수 `DRAFT_API_TOKEN`)에 둔 토큰 하나를 요청 헤더로 확인한다. 설정값이 비어 있으면 모든 요청을 거부한다.
- 세션 로그인과 따로 둔다. 초안 API는 쿠키 없이 토큰만 보고, 이 토큰으로는 `/api/admin/` 주소를 부를 수 없다.
- 초안 상태인 글만 다룬다. 게시와 삭제는 할 수 없다.

이미 있던 보안 설정(`SecurityConfig`)은 세션 쿠키 방식이다. `/api/admin/**`은 관리자만, 나머지는 누구나 부를 수 있고, 내용을 바꾸는 요청에는 CSRF 토큰이 필요하다.

## 선택지

### 1. 인증을 어디에 둘 것인가

| | 방법 | 장점 | 단점 |
| --- | --- | --- | --- |
| A | 기존 설정 하나에 토큰 필터를 더하고 `/api/drafts/**`에 권한 규칙을 한 줄 더한다 | 설정이 한곳에 있다 | 토큰 필터가 모든 주소의 요청에 걸린다. 초안 API에도 세션과 CSRF 검사가 그대로 적용돼서, 주소별로 끄는 예외를 따로 적어야 한다 |
| B | `/api/drafts`만 맡는 설정을 하나 더 만든다 | 그 설정 안에서는 세션, CSRF, 로그아웃을 통째로 끌 수 있다. 토큰 필터가 다른 주소에는 아예 없다 | 설정이 둘이 된다. 어느 설정이 어느 주소를 맡는지 순서(`@Order`)를 알아야 한다 |

A는 해 보지 않았다. 아래 "고른 것과 이유"의 판단은 코드를 써 보기 전에 한 것이다.

### 2. 게시된 글을 초안 API로 다루려 할 때의 응답

이슈는 "거부하기. 응답 코드는 백엔드가 정한다"까지만 정했다.

| | 응답 | 장점 | 단점 |
| --- | --- | --- | --- |
| A | 404. 없는 글과 같은 응답 | 조회와 수정의 응답이 같다. "초안 API에서 게시된 글은 없는 글"이라는 규칙 하나로 설명된다 | 왜 없는지(지워졌는지, 게시됐는지)를 상태 코드로는 알 수 없다 |
| B | 409나 403. 글은 있지만 다룰 수 없다고 알림 | 이유가 상태 코드에 드러난다 | 조회(GET)에 409는 어색하다. 없는 글과 게시된 글을 구분해 주므로 응답이 두 가지가 된다 |

### 3. 토큰을 어떻게 비교할 것인가

| | 방법 | 단점 |
| --- | --- | --- |
| A | `equals`로 글자 비교 | 앞에서부터 비교하다 다른 글자에서 멈춘다. 응답에 걸린 시간으로 앞의 몇 글자가 맞았는지 짐작할 여지가 있다 |
| B | `MessageDigest.isEqual`로 바이트 비교 | 길이가 다르면 비교할 방법을 따로 정해야 한다 |
| C | 두 값을 SHA-256으로 바꾼 뒤 `MessageDigest.isEqual` | 요청마다 SHA-256을 한 번 계산한다 |

## 고른 것과 이유

### 1. 설정을 둘로 나눴다 (B)

```java
// DraftApiSecurityConfig
@Bean
@Order(1)
SecurityFilterChain draftApiSecurityFilterChain(HttpSecurity http, DraftApiProperties properties) throws Exception {
    http.securityMatcher("/api/drafts", "/api/drafts/**")
            .authorizeHttpRequests(authorize -> authorize.anyRequest().hasRole(DraftTokenFilter.ROLE))
            .addFilterBefore(new DraftTokenFilter(properties), AuthorizationFilter.class)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .csrf(AbstractHttpConfigurer::disable)
            // ...
```

- `securityMatcher`가 이 설정이 맡을 주소를 정한다. `@Order(1)`이라 기존 설정보다 먼저 본다. 기존 설정에는 순서를 적지 않았고, 나머지 주소를 맡는다.
- `STATELESS`는 세션을 만들지도 읽지도 않게 한다. 관리자로 로그인한 세션이 있어도 초안 API는 그 로그인을 모른다.
- 토큰이 맞으면 `ROLE_DRAFT_API`를 그 요청에만 준다. 관리자 권한(`ROLE_ADMIN`)과 이름이 달라서, 설령 이 권한이 다른 주소로 새어도 `/api/admin/**`의 `hasRole("ADMIN")`을 통과하지 못한다.
- 토큰 필터는 `@Component`로 등록하지 않고 `new`로 만들어 이 설정에만 건다. 스프링 빈으로 등록한 필터는 Spring Boot가 모든 주소의 요청에 건다.
- CSRF 검사를 껐다. CSRF는 브라우저가 쿠키를 저절로 붙여 보내는 것을 이용하는 공격이다. 이 설정은 쿠키를 보지 않으므로 막을 대상이 없다. AI가 `curl`로 부를 때 CSRF 토큰을 먼저 받아 오게 할 이유도 없다.

막히는지 확인한 것(로컬에 띄운 서버, 2026-12-09):

| 요청 | 결과 |
| --- | --- |
| 토큰 없이 `GET /api/drafts` | 401, `WWW-Authenticate: Bearer` |
| 관리자로 로그인한 쿠키만으로 `GET /api/drafts` | 401 |
| 맞는 토큰으로 `GET /api/admin/posts` | 401 |
| 맞는 토큰으로 `POST /api/admin/posts/{id}/publish` (CSRF 토큰 없음) | 403. 기존 설정의 CSRF 검사에서 먼저 끝난다 |
| 맞는 토큰과 CSRF 토큰으로 관리자 주소 일곱 가지와 `GET /api/auth/me` | 401 (서버를 띄우지 않은 테스트 `초안_토큰으로는_관리자_주소와_로그인이_필요한_주소를_부를_수_없다`) |

"쿠키만으로는 안 된다"는 테스트는 로그인 정보를 세션에 넣어 보낸다.

```java
MockHttpSession session = new MockHttpSession();
session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, securityContext);

mockMvc.perform(get("/api/admin/posts").session(session)).andExpect(status().isOk());      // 관리자 세션이 맞다
mockMvc.perform(get("/api/drafts").session(session)).andExpect(status().isUnauthorized()); // 초안 API는 세션을 보지 않는다
```

다른 테스트가 쓰는 `.with(user("...").roles("ADMIN"))`를 쓰지 않은 이유: 그 도구는 로그인 정보를 세션이 아니라 요청에 직접 넣는다고 알고 있다. 그러면 "세션을 읽지 않는다"를 확인하는 테스트가 되지 않는다. `.with(user(...))`로 초안 API를 불렀을 때 어떤 응답이 오는지는 해 보지 않았다.

### 2. 게시된 글은 404로 알린다 (A)

- 응답의 `code`는 `DRAFT_NOT_FOUND`이고, `message`에 "없는 글이거나 게시된 글이다. 게시된 글은 초안 API로 읽거나 고칠 수 없다"를 적었다. 상태 코드로는 구분하지 않지만, AI가 메시지를 읽으면 다음에 할 일을 알 수 있다.
- 수정은 글을 잡아 둔 뒤(`findForUpdateById`)에 상태를 본다. 관리자의 게시와 같은 순간에 오면 둘 중 하나가 먼저 끝나고, 게시가 먼저면 수정은 게시된 글을 보고 404로 끝난다. 잠그지 않고 상태를 먼저 보면, 확인과 저장 사이에 게시가 끼어들어 게시된 글이 초안 API로 바뀔 수 있다. 같은 순간에 부르는 테스트는 쓰지 않았다. 행 잠금 자체는 #71에서 확인한 방법이다(`docs/2026-12-09-version-check-needs-row-lock.md`).

### 3. SHA-256으로 바꾼 뒤 비교한다 (C)

```java
// DraftTokenFilter
private boolean matches(String token) {
    return expectedDigest != null && MessageDigest.isEqual(expectedDigest, digest(token));
}
```

- 바꾼 값은 길이가 항상 32바이트라서 길이가 다른 경우를 따로 다루지 않아도 된다.
- 설정값이 비어 있으면 `expectedDigest`가 `null`이다. 그러면 무엇을 보내도 통과하지 못한다. "비어 있는 설정값"과 "비어 있는 토큰(`Authorization: Bearer `)"이 같다고 통과하는 일을 막으려고, 비교하기 전에 `null`인지부터 본다. 테스트 `설정값이_비어_있으면_비어_있는_토큰을_보내도_권한을_주지_않는다`가 확인한다.
- A와 B의 차이(응답 시간으로 짐작할 수 있는지)를 실제로 재 보지는 않았다. 알려진 주의 사항을 따른 것이다.

### 이슈에 없이 더한 것: 토큰의 최소 길이

설정값이 32자보다 짧으면 쓰지 않고 모든 요청을 401로 거부한다. 서버는 정상으로 뜨고 로그에 경고가 한 줄 남는다.

- 이유: 초안 API에는 틀린 횟수를 세어 막는 장치가 없다. 짧은 토큰은 여러 번 넣어 보는 것으로 맞힐 수 있다.
- 서버가 뜨지 않게 하는 방법도 있었다. 초안 API의 설정 실수 때문에 블로그 전체가 뜨지 않는 것은 지나치다고 봐서 고르지 않았다.

## 감수한 것

- 보안 설정이 둘이다. 새 주소를 만들 때 어느 설정이 맡는지 알아야 한다. `/api/drafts`로 시작하는 주소는 모두 토큰이 필요하고, 그 밖은 기존 설정의 규칙을 따른다.
- 토큰이 하나뿐이다. 누가 불렀는지 구분할 수 없고, 토큰을 바꾸려면 환경 변수를 바꾸고 서버를 다시 띄워야 한다. 기획이 "발급 화면 없이 토큰 하나"로 정한 것이라 그대로 따랐다. AI를 여러 곳에서 쓰게 되거나 토큰이 새어 나간 일이 생기면 다시 본다.
- 틀린 횟수를 세어 막는 장치가 없다. 최소 길이로 대신했다.
- 404로는 "지워졌는지 게시됐는지"를 구분할 수 없다. 메시지로만 알린다.
- 배포 환경(프록시 뒤)에서는 확인하지 못했다. 프록시가 `Authorization` 헤더를 넘기는지, 접속 로그에 그 값이 남지 않는지는 인프라에 확인을 부탁했다.

## 배운 점

- `SecurityFilterChain`은 여러 개 둘 수 있고, 요청 하나는 주소가 맞는 첫 번째 것 하나만 거친다. "이 주소들은 인증 방식이 아예 다르다"면 규칙을 한 줄 더하는 것보다 설정을 나누는 쪽이 예외가 적다.
- 필터를 스프링 빈으로 등록하면 보안 설정과 상관없이 모든 요청에 걸린다. 특정 설정에만 걸 필터는 `new`로 만든다.
- 두 인증 방식이 서로의 주소를 넘보지 못하는지는 양쪽 방향을 모두 테스트로 남긴다. 한쪽만 확인하면 다른 쪽이 열려 있어도 모른다.

## 글로 쓸 때 강조할 것

- "AI에게 글을 올릴 권한은 주되, 공개할 권한은 주지 않는다"를 주소(게시와 삭제 주소가 없음), 권한(이름이 다른 역할), 상태 확인(초안만) 세 겹으로 막은 것.
- 비어 있는 설정값과 비어 있는 토큰이 "같다"고 통과하는 실수. 테스트로 남긴 이유.
- 설정을 나눈 뒤의 표(누가 무엇으로 어느 주소를 부르면 몇 번이 오는지).
