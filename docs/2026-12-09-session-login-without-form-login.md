---
title: "Spring의 기본 로그인을 끄고 JSON으로 세션 로그인을 받으며 직접 챙긴 것 네 가지"
date: 2026-12-09
stage: 3
type: 새로 배운 것
tags: [Spring Security, Spring Session JDBC, 세션 쿠키, CORS, formLogin, 사전 요청]
status: 메모
related: 이슈 #70, 풀 리퀘스트 #77(1b9ad0e, 28d256c), backend/src/main/java/my/konglog/auth/SecurityConfig.java, backend/src/main/java/my/konglog/auth/AuthController.java, backend/src/main/java/my/konglog/config/CorsConfig.java, backend/src/main/resources/application.yaml, docs/2026-12-09-session-concurrent-first-write.md
---

## 한 줄 요약

`formLogin`을 끄고 컨트롤러에서 로그인을 받으면 Spring이 알아서 하던 일(로그인 정보를 세션에 저장하기, 돌아갈 주소 기억하기, CORS를 로그인 확인보다 먼저 적용하기)을 하나씩 직접 정해야 한다. 각각을 빼거나 켜면 어떻게 되는지 코드를 잠깐 바꿔 가며 실제로 보냈다.

## 상황

#70에서 관리자 로그인을 만들었다. 조건은 이랬다.

- 로그인은 세션 쿠키 방식이다. 세션은 DB에 저장한다(Spring Session JDBC).
- 로그인 화면은 프론트엔드(Next.js)가 만든다. 백엔드는 JSON을 받고 JSON을 내려준다.
- 로컬에서는 프론트(`localhost:3000`)와 백엔드(`localhost:8080`)의 포트가 다르다.

Spring Security의 기본 로그인(`formLogin`)은 폼으로 받고, 로그인 화면으로 보내는 동작이 딸려 있다. 그래서 끄고 `AuthController`가 직접 받는다.

이 노트를 쓰는 방법에 대해: 구현한 날(2026-12-07)의 시행착오는 남아 있지 않다. 아래 결과는 풀 리퀘스트를 검토한 날(2026-12-09)에 `9ed16dc`의 코드를 한 군데씩 잠깐 바꾸고 서버를 띄워 다시 보낸 것이다. 바꾼 코드는 커밋하지 않았다.

## 알게 된 것

### 1. 로그인 정보를 세션에 저장하는 줄을 직접 불러야 한다

`login()`은 이메일과 비밀번호를 확인한 뒤 아래를 직접 한다.

```java
sessionAuthenticationStrategy.onAuthentication(authentication, request, response); // 새 세션 만들기
csrfTokenRepository.saveToken(csrfTokenRepository.generateToken(request), request, response); // 새 CSRF 토큰
SecurityContext context = SecurityContextHolder.createEmptyContext();
context.setAuthentication(authentication);
SecurityContextHolder.setContext(context); // 지금 이 요청에서 로그인한 사람으로 인식
securityContextRepository.saveContext(context, request, response); // 다음 요청부터 인식되게 세션에 저장
```

마지막 줄을 빼고 보낸 결과:

| | 마지막 줄이 있을 때 | 뺐을 때 |
| --- | --- | --- |
| `POST /api/auth/login` | 200, 세션 쿠키 | 200, 세션 쿠키 |
| 그 쿠키로 `GET /api/auth/me` | 200 | 401 |

로그인 응답만 보면 성공한 것처럼 보인다. 쿠키도 내려온다. 다음 요청을 보내야 알 수 있다.

### 2. "돌아갈 주소 기억"을 끄지 않으면 로그인하지 않은 요청이 세션을 만든다

기본 동작은 로그인이 필요한 주소에 로그인 없이 온 요청의 주소를 세션에 적어 두었다가, 로그인 뒤 그 주소로 돌려보내는 것이다. 화면은 프론트가 맡으므로 껐다.

```java
.requestCache(AbstractHttpConfigurer::disable)
```

이 줄을 빼고, 쿠키 없이 `GET /api/admin/posts`를 보낸 결과. 응답은 모두 401이다.

| 요청의 `Accept` 헤더 | 생긴 세션 | 세션 쿠키 | 세션에 담긴 값 |
| --- | --- | --- | --- |
| 없음 | 1 | 내려옴 | `SPRING_SECURITY_SAVED_REQUEST` |
| `application/json` | 0 | 없음 | |
| `text/html,application/xhtml+xml,*/*;q=0.8` (브라우저가 주소창에서 보내는 모양) | 1 | 내려옴 | `SPRING_SECURITY_SAVED_REQUEST` |

줄이 있을 때는 세 경우 모두 세션이 생기지 않았다.

- 세션을 DB에 두기 때문에, 생긴 세션은 `spring_session`의 줄이고 14일 동안 남는다.
- `Accept: application/json`으로 보낸 요청은 줄을 빼도 세션을 만들지 않았다. JSON을 바라는 요청은 기억하지 않는 것으로 보인다. 그래서 `fetch`로만 확인하면 이 차이가 보이지 않을 수 있다.

### 3. CORS는 로그인 확인보다 먼저 적용돼야 한다

로그인을 만들기 전에는 CORS 규칙을 Spring MVC에 두었다(`WebMvcConfigurer.addCorsMappings`). Spring Security를 넣으면서 규칙을 `CorsConfigurationSource` 빈으로 옮기고, 필터 설정에 `.cors(Customizer.withDefaults())`를 넣었다.

브라우저는 내용을 바꾸는 요청을 보내기 전에 OPTIONS 요청으로 먼저 물어본다(사전 요청). 사전 요청에는 쿠키가 없다. `http://localhost:3000`에서 온 사전 요청을 세 가지 구성에 보낸 결과:

| 사전 요청의 주소 | 지금 구성 (빈 + `.cors()`) | 규칙을 MVC에 두고 `.cors()` 없음 | 규칙을 MVC에 두고 `.cors()` 있음 |
| --- | --- | --- | --- |
| `/api/admin/posts` (관리자만) | 200 | **401** | 200 |
| `/api/auth/me` (로그인 필요) | 200 | **401** | 200 |
| `/api/auth/login` (누구나) | 200 | 200 | 200 |

- 막히는 것은 로그인이 필요한 주소의 사전 요청뿐이다. 누구나 부를 수 있는 주소는 로그인 확인을 그냥 지나 MVC까지 가서 CORS 처리를 받는다. 그래서 로그인 API만 보내 보면 문제가 없어 보인다.
- 사전 요청이 401이면 브라우저는 본 요청을 보내지 않는다.
- 세 번째 열은 노트를 쓰며 처음 확인한 것이다. 규칙을 MVC에 둔 채로 `.cors(Customizer.withDefaults())` 한 줄만 넣어도 통과했다. 필요한 것은 규칙을 옮기는 일이 아니라 Spring Security가 CORS를 먼저 처리하게 하는 그 한 줄이었다. 풀 리퀘스트는 빈으로 옮기는 쪽을 골랐고, 그대로 두었다.

고치기 전 (`1b9ad0e`의 앞):

```java
public class CorsConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (corsProperties.allowedOrigins().isEmpty()) {
            return;
        }
        registry.addMapping("/api/**")
                .allowedOrigins(corsProperties.allowedOrigins().toArray(String[]::new))
                .allowedMethods("GET")
                .allowCredentials(false);
    }
}
```

고친 뒤 (`28d256c`. 허용하는 방식과 쿠키도 여기서 넓혔다):

```java
public class CorsConfig {

    @Bean
    CorsConfigurationSource corsConfigurationSource(CorsProperties corsProperties) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        if (corsProperties.allowedOrigins().isEmpty()) {
            return source;
        }
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(corsProperties.allowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE"));
        configuration.setAllowedHeaders(ALLOWED_HEADERS);
        configuration.setAllowCredentials(true);
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }
}
```

CORS 테스트도 Spring Security를 거치게 해야 실제 서버와 같아진다. 테스트 세 개에 `apply(springSecurity())`를 붙였다.

```java
mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
```

### 4. 세션 쿠키는 로그인할 때 한 번만 내려온다

"14일 동안 요청이 없으면 로그인이 끝나고, 요청이 올 때마다 다시 14일로 늘어난다"로 정했다. 이것을 쿠키의 유효 기간으로 만들 수는 없었다.

로그인한 뒤 `GET /api/auth/me`를 두 번 보낸 결과:

```
login status=200 set-cookie=[SESSION=...; Max-Age=34560000; Expires=Thu, 13 Jan 2028 06:29:27 GMT; Path=/; Secure; HttpOnly; SameSite=Lax]
me#1  status=200 set-cookie=[]
me#2  status=200 set-cookie=[]
```

쿠키는 로그인 응답에만 실려 온다. 쿠키의 기간을 14일로 주면 요청을 계속 보내도 로그인한 날부터 14일 뒤에 무조건 풀린다. 기간을 주지 않으면 브라우저를 닫을 때 풀린다.

그래서 둘을 나눴다. 쿠키는 길게 두고, 로그인이 끝나는 때는 서버의 세션 만료가 정한다.

```yaml
spring:
  session:
    # 이 시간 동안 요청이 없으면 로그인이 끝난다. 요청이 올 때마다 다시 이만큼으로 늘어난다.
    timeout: 14d

server:
  servlet:
    session:
      cookie:
        # 브라우저를 닫아도 쿠키가 남게 한다. 400일은 브라우저가 받아 주는 가장 긴 기간이다.
        max-age: 400d
```

- `Max-Age=34560000`이 400일이다(400 × 24 × 60 × 60).
- 서버 쪽 14일은 테스트 `세션은_DB에_저장되고_14일_동안_요청이_없으면_끝난다`가 `spring_session.max_inactive_interval`이 1209600초인지로 확인한다.
- "400일이 브라우저가 받아 주는 가장 긴 기간"이라는 것은 설정 파일의 주석에 적힌 것이고, 이 노트를 쓰며 따로 확인하지는 않았다.
- 14일이 지나 세션이 끝난 뒤 실제로 401이 되는지는 기다려 보지 않았다.

## 써 본 방법

코드를 한 군데만 바꾼 구성을 만들고, 같은 요청 묶음을 보내는 임시 테스트를 구성마다 돌려 결과를 나란히 놓았다.

| 구성 | 바꾼 것 |
| --- | --- |
| 지금 구성 | 없음 |
| MVC에 CORS, `.cors()` 없음 | `CorsConfig`를 `WebMvcConfigurer`로 되돌리고 `SecurityConfig`에서 `.cors(...)` 줄 삭제 |
| MVC에 CORS, `.cors()` 있음 | `CorsConfig`만 `WebMvcConfigurer`로 되돌림 |
| 돌아갈 주소 기억 켬 | `.requestCache(AbstractHttpConfigurer::disable)` 줄 삭제 |
| 세션에 저장 안 함 | `securityContextRepository.saveContext(...)` 줄 삭제 |

임시 테스트는 `@SpringBootTest(webEnvironment = RANDOM_PORT)`로 서버를 실제로 띄우고 `java.net.http.HttpClient`로 보냈다. 사전 요청은 이렇게 보냈다.

```java
HttpRequest.newBuilder(uri("/api/admin/posts"))
        .header("Origin", "http://localhost:3000")
        .header("Access-Control-Request-Method", "POST")
        .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
```

세션이 생겼는지는 응답의 `Set-Cookie`와 `select count(*) from spring_session`을 함께 봤다.

구성마다 돌린 뒤 `git checkout`으로 되돌렸다.

## 배운 점

- 프레임워크가 기본으로 해 주던 것을 끄면, 무엇을 해 주고 있었는지를 목록으로 알아야 한다. 빠뜨린 것은 오류로 드러나지 않았다. 로그인 응답은 200이었고, 사전 요청은 누구나 부를 수 있는 주소에서는 통과했고, 세션은 조용히 쌓였다.
- 세 가지 모두 "한 번 보내 본 것"으로는 보이지 않았다. 다음 요청을 보내야(1번), 로그인이 필요한 주소로 보내야(3번), DB의 줄 수를 세야(2번) 보였다.
- "이 줄이 왜 있는가"는 그 줄을 빼고 돌려 보는 것이 가장 빨랐다. 주석과 커밋 메시지에 이유가 적혀 있었지만, 빼고 돌리니 조건이 더 정확해졌다. 2번은 `Accept` 헤더에 따라 다르다는 것, 3번은 로그인이 필요한 주소에서만 그렇다는 것과 한 줄로도 된다는 것이 그렇게 나왔다.
- 쿠키의 수명과 로그인의 수명은 다른 것이다. 쿠키는 브라우저가 번호표를 얼마나 들고 있을지이고, 로그인이 언제 끝나는지는 서버가 정한다.

## 글로 쓸 때 강조할 것

- 3번의 표. "로그인 API는 되는데 관리자 API만 CORS 오류"라는 증상으로 만나게 되는 문제다.
- 1번의 "로그인은 200인데 다음 요청이 401".
- 4번을 그림으로: 쿠키 400일과 세션 14일을 한 시간 축에 놓기.
- 구현한 날의 기록이 아니라 검토한 날 다시 돌려 본 결과라는 점은 글에서도 밝힌다.
- 이어지는 이야기: `docs/2026-12-09-session-concurrent-first-write.md`(같은 로그인에서 동시 요청이 500이던 문제).
