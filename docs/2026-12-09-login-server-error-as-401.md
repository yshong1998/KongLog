---
title: "DB가 고장 났는데 로그인 화면에는 '비밀번호가 틀렸다'고 나왔다: 로그인 실패와 서버 고장이 같은 예외로 오는 것"
date: 2026-12-09
stage: 3
type: 문제 해결
tags: [Spring Security, 로그인, 예외 처리, 401, 500, 테스트]
status: 메모
related: 이슈 #89, 풀 리퀘스트 #91(fe985cf), 이슈 #70의 요청 문서 댓글(back_req_004), backend/src/main/java/my/konglog/auth/AuthController.java, backend/src/test/java/my/konglog/auth/AuthApiTest.java
---

## 한 줄 요약

Spring Security는 회원을 찾다가 난 DB 오류도 "로그인 실패"와 같은 부모 타입(`AuthenticationException`)의 예외로 던진다. 그 타입을 통째로 401로 바꾸면 서버 고장이 "이메일 또는 비밀번호가 올바르지 않다"로 보이고 기록도 남지 않는다. 틀린 입력(`BadCredentialsException`)만 401로 두고 나머지는 기록하고 500으로 내보냈다. 500으로 내보낼 때 원래 예외를 그대로 던지거나 원인으로 붙여 던지면 다시 401이 된다.

## 상황

#70에서 로그인을 직접 받는 컨트롤러를 만들었다. Spring이 기본으로 주는 로그인 방식을 쓰지 않아서, 이메일과 비밀번호를 확인하는 호출과 실패했을 때의 응답을 직접 쓴다.

#77을 합치기 전 검토에서 "코드를 읽고 판단한 것, 돌려 보지 않음"으로 아래가 남았고, #89에서 다뤘다.

> 로그인을 확인하다 난 예외를 전부 401로 바꾼다. 회원을 찾다가 DB 오류가 났을 때의 예외도 같은 부모 타입이라 함께 401이 될 것으로 본다.

## 겪은 것

고치기 전에 먼저 재현했다. 회원을 찾는 조회만 일부러 예외를 던지게 하고 맞는 비밀번호로 로그인하는 테스트를 넣었다.

```
회원을_찾다가_서버_쪽_오류가_나면_로그인_실패가_아니라_500이고_기록에_남는다
org.opentest4j.AssertionFailedError:
expected: 500
 but was: 401
```

- 응답은 401이었고 본문은 틀린 비밀번호일 때와 같았다.
- 테스트가 던진 예외의 문구("테스트가 일부러 낸 조회 오류")는 서버 기록에 0건이었다. 관리자가 맞는 비밀번호를 넣고 401을 받아도 서버에서 원인을 찾을 단서가 없다.

고치기 전의 코드:

```java
private Authentication authenticate(LoginRequest login) {
    try {
        return authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(login.email().strip(), login.password()));
    } catch (AuthenticationException e) {
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않다", e);
    }
}
```

## 원인

고친 뒤 기록에 남은 예외의 앞부분이다. 조회에서 난 예외를 Spring Security가 자기 예외로 감싸서 던진다.

```
ERROR ... my.konglog.auth.AuthController : 로그인을 확인하다 서버 쪽 오류가 났다

org.springframework.security.authentication.InternalAuthenticationServiceException: 테스트가 일부러 낸 조회 오류
	at org.springframework.security.authentication.dao.DaoAuthenticationProvider.retrieveUser(DaoAuthenticationProvider.java:121) ~[spring-security-core-7.1.3.jar:7.1.3]
	at org.springframework.security.authentication.dao.AbstractUserDetailsAuthenticationProvider.authenticate(AbstractUserDetailsAuthenticationProvider.java:145)
	at org.springframework.security.authentication.ProviderManager.authenticate(ProviderManager.java:185)
```

- 없는 이메일, 틀린 비밀번호: `BadCredentialsException`
- 회원을 찾다가 난 오류: `InternalAuthenticationServiceException`
- 둘 다 `AuthenticationException`의 자식이다. `catch (AuthenticationException e)`는 둘을 구분하지 않는다.

## 시도한 것

`BadCredentialsException`만 401로 두고, 나머지를 어떻게 내보낼지 세 가지를 돌려 봤다. 같은 테스트로 확인했다.

| 나머지 예외를 내보내는 방법 | 응답 |
| --- | --- |
| 그대로 다시 던진다: `throw e;` | **401** |
| 다른 예외에 원인으로 붙여 던진다: `throw new IllegalStateException("...", e);` | **401** |
| 다른 예외를 원인 없이 던진다: `throw new IllegalStateException("...");` | 500 |
| `throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "...", e);` | 500 |

- 위의 두 줄이 401인 것은 예상하지 못했다. 컨트롤러 밖으로 나간 예외를 Spring Security가 다시 보고, 원인을 따라 올라가다 `AuthenticationException`이 있으면 "로그인하지 않은 요청"으로 다뤄 401로 답하는 것으로 보인다. 원인을 떼면 500이 되는 것으로 확인했다. Spring Security의 코드를 열어 보지는 않았다.
- 이 두 경우 컨트롤러가 남긴 기록은 있었다. 응답만 401이었다.
- `ResponseStatusException`은 원인을 붙여도 500이다. Spring MVC가 컨트롤러 단계에서 응답으로 바꿔서 예외가 밖으로 나가지 않기 때문으로 본다.
- 셋째 방법은 500이지만 기록에 원래 예외가 남지 않는다(톰캣이 `IllegalStateException`만 기록한다). 직접 기록을 남기면 되지만 쓰지 않았다.

## 해결

```java
private Authentication authenticate(LoginRequest login) {
    try {
        return authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(login.email(), login.password()));
    } catch (BadCredentialsException e) {
        // 없는 이메일과 틀린 비밀번호가 여기로 온다.
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않다", e);
    } catch (AuthenticationException e) {
        log.error("로그인을 확인하다 서버 쪽 오류가 났다", e);
        throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "로그인을 확인하지 못했다", e);
    }
}
```

- 500의 본문은 다른 오류와 같은 JSON 모양이다(`timestamp`, `status`, `error`, `path`). 예외의 문구는 응답에 나가지 않는다.
- 기록에는 이메일과 비밀번호를 적지 않는다. 실제 DB 오류의 문구에도 SQL의 `?`만 있고 이메일 값은 없었다.
- "없는 이메일과 틀린 비밀번호의 응답이 같다"는 것은 그대로다. 원래 있던 테스트가 통과한다.

### 조회가 실패하는 상황을 만든 방법

이슈에 "테스트에서 어떻게 만들지 정해지지 않았다"고 적혀 있던 부분이다. 세션도 같은 DB에 있어서 DB를 통째로 끊을 수는 없다.

- 테스트: 회원 조회만 바꿨다. `@MockitoSpyBean`은 진짜 객체를 그대로 쓰면서 고른 메서드만 다르게 동작하게 한다. 다른 테스트의 조회는 진짜로 돈다.

  ```java
  @MockitoSpyBean
  MemberRepository memberRepository;

  doThrow(new DataAccessResourceFailureException("테스트가 일부러 낸 조회 오류"))
          .when(memberRepository)
          .findByEmail(anyString());
  ```

- 기록에 남았는지는 `OutputCaptureExtension`으로 봤다. 테스트 메서드가 `CapturedOutput`을 받아 `assertThat(output).contains(...)`로 확인한다.
- 실제 DB 오류로도 한 번 봤다. 버릴 스키마로 서버를 띄우고 `alter table member rename to member_hidden`으로 조회가 실패하게 했다.

  ```
  {"timestamp":"2026-12-09T07:20:02.456Z","status":500,"error":"Internal Server Error","path":"/api/auth/login"}

  WARN  ... org.hibernate.orm.jdbc.error : ERROR: relation "member" does not exist
  ERROR ... my.konglog.auth.AuthController : 로그인을 확인하다 서버 쪽 오류가 났다
  org.springframework.security.authentication.InternalAuthenticationServiceException: JDBC exception executing SQL [ERROR: relation "member" does not exist
  Caused by: org.springframework.dao.InvalidDataAccessResourceUsageException: ...
  Caused by: org.postgresql.util.PSQLException: ERROR: relation "member" does not exist
  ```

  이름을 되돌리니 같은 요청이 200이었다.

## 확인하지 않은 것

- `BadCredentialsException`과 `InternalAuthenticationServiceException` 말고 어떤 예외가 올 수 있는지 전부 확인하지 않았다. 잠긴 계정, 만료된 계정 같은 예외도 `AuthenticationException`의 자식인데, 지금은 그런 상태가 없어서 오지 않는다. 4단계에서 계정 상태가 생기면 그 예외는 지금 코드에서 500이 된다. 그때 다시 본다.
- 실제 서버에서는 보지 않았다.

## 배운 점

- 예외를 잡을 때 부모 타입으로 잡으면 "어떤 일들이 그 타입으로 오는지"를 다 알아야 한다. 이름이 `AuthenticationException`이어도 서버 고장이 들어 있었다.
- 틀린 입력과 서버 고장을 같은 응답으로 내보내면 사용자는 틀리지 않은 것을 고치려 하고, 운영하는 쪽은 고장을 모른다.
- "다시 던지면 500이 되겠지"는 추측이었다. 돌려 보니 401이었다. 원인으로 붙이기만 해도 그랬다.
- 코드만 읽고 낸 지적은 고치기 전에 재현부터 한다. 이번에는 지적이 맞았지만, 재현 테스트가 그대로 고친 뒤의 확인이 됐다.

## 글로 쓸 때 강조할 것

- 증상에서 시작한다: 맞는 비밀번호인데 401, 서버 기록은 비어 있음.
- "시도한 것"의 표. 그대로 던지기와 원인으로 붙이기가 둘 다 401이라는 것이 이 글에서 가장 덜 알려진 부분이다. 글로 옮기기 전에 Spring Security의 코드에서 이유를 확인한다.
- 고장을 테스트에서 만드는 방법(조회 하나만 실패시키기)과 실제 DB로 한 번 더 본 방법을 나란히 둔다.
