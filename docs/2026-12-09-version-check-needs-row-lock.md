---
title: "버전 확인만으로는 동시에 온 저장 요청을 못 막았다: @Version에 행 잠금을 더한 이유"
date: 2026-12-09
stage: 3
type: 결정
tags: [JPA, Hibernate, 낙관적 잠금, 비관적 잠금, PostgreSQL, 동시 요청]
status: 메모
related: 이슈 #71, 풀 리퀘스트 #97(9011d19, a97fd6b), backend/src/main/java/my/konglog/post/PostRepository.java, backend/src/main/java/my/konglog/post/AdminPostService.java, backend/src/test/java/my/konglog/post/AdminPostConcurrencyTest.java
---

## 한 줄 요약

"읽은 뒤에 글이 바뀌었으면 409"를 버전 숫자 비교로 만들었는데, 같은 요청이 동시에 오면 둘 다 비교를 통과하고 뒤에 저장하는 쪽이 409가 아닌 예외로 끝났다. 글을 고치는 요청이 글의 행을 먼저 잡게 해서(행 잠금) 하나씩 처리되게 했다. 버전 확인은 요청과 요청 사이를, 행 잠금은 한 요청이 처리되는 동안을 맡는다.

## 상황

#71에서 관리자 글 API를 만들었다. 에디터를 연 뒤 초안 API(AI)가 같은 글을 고쳤을 수 있어서, 기획에 "저장할 때 알리고 덮어쓸지 다시 불러올지 묻는다"가 있다.

그래서 글에 버전을 두었다.

- 글에 `version` 칸. 글이 바뀌어 저장될 때마다 1씩 늘어난다. JPA의 `@Version`을 붙이면 Hibernate가 알아서 늘린다.
- 고치기 요청(`PUT /api/admin/posts/{id}`)은 글을 읽을 때 받은 `version`을 함께 보낸다.
- 서버는 글을 읽어 지금 버전과 비교한다. 다르면 저장하지 않고 409(`VERSION_CONFLICT`)와 지금 버전(`currentVersion`)을 내려준다.

```java
// AdminPostService
private static void checkVersion(Post post, Long requested) {
    if (requested == null) {
        throw PostApiException.invalidInput("version", "버전이 없다. 글을 읽을 때 받은 version을 넣어야 한다");
    }
    if (requested != post.getVersion()) {
        throw PostApiException.versionConflict(post.getVersion());
    }
}
```

차례로 오는 요청은 이것으로 충분하다. 문제는 같은 버전을 든 요청이 **동시에** 올 때다. 저장 버튼을 빠르게 두 번 누르면 생긴다. #70에서 로그인 버튼을 두 번 눌렀을 때 한쪽이 500이 된 적이 있어서(`docs/2026-12-09-session-concurrent-first-write.md`), 이번에는 처음부터 동시 요청을 테스트로 썼다.

## 겪은 것

테스트는 같은 버전으로 고치는 요청 4개를 스레드 4개에서 한꺼번에 시작한다. 요청마다 본문이 다르다. 기대는 "하나만 저장되고 나머지 셋은 `VERSION_CONFLICT`"다.

```java
// AdminPostConcurrencyTest
List<String> outcomes = atOnce(i -> adminPostService
        .update(created.id(), request(TITLE, "concurrent-update", "본문 " + i, created.version()), false)
        .content());

assertThat(outcomes).filteredOn(outcome -> outcome.startsWith("본문 ")).hasSize(1);
assertThat(outcomes).filteredOn(outcome -> !outcome.startsWith("본문 ")).containsOnly("VERSION_CONFLICT");
```

행 잠금은 이 문제를 예상하고 처음부터 넣어 두었다. 테스트가 한 번에 통과해서, 잠금이 정말 필요한지 보려고 잠금을 빼고(글을 그냥 `findById`로 읽게 바꾸고) 다시 돌렸다. 테스트가 실패했다. `VERSION_CONFLICT`가 아니라 이 예외가 나왔다.

```
org.springframework.orm.ObjectOptimisticLockingFailureException: Unexpected row count (expected row count 1 but was 0) [update post set content=?,created_at=?,edited_at=?,published_at=?,slug=?,status=?,summary=?,title=?,updated_at=?,version=? where id=? and version=?] for entity [my.konglog.post.Post with id '2054']
Caused by: org.hibernate.StaleObjectStateException: Unexpected row count (expected row count 1 but was 0) [update post set ... where id=? and version=?] for entity [my.konglog.post.Post with id '2054']
Caused by: org.hibernate.StaleStateException: Unexpected row count (expected row count 1 but was 0) [update post set ... where id=? and version=?]
```

- 확인한 것: 서비스 메서드에서 이 예외가 그대로 나왔다.
- 확인하지 않은 것: HTTP로 보냈을 때의 응답. 이 예외를 처리하는 곳이 없으니 500일 것으로 본다. 직접 보내 보지는 않았다.

## 원인

두 요청 A, B가 버전 3을 들고 동시에 왔을 때 일어나는 순서다.

1. A가 글을 읽는다. 버전 3. 비교 통과.
2. B가 글을 읽는다. 아직 A가 저장하기 전이라 버전 3. 비교 통과.
3. A가 저장한다. `update post set ..., version=4 where id=? and version=3`. 한 줄이 바뀐다.
4. B가 저장한다. 같은 SQL인데 버전이 이미 4라서 `where version=3`에 맞는 줄이 없다. 바뀐 줄이 0개다.
5. Hibernate가 "한 줄이 바뀌어야 하는데 0줄이다"를 보고 예외를 던진다.

`@Version`은 4번에서 B의 저장을 막아 주긴 한다. 그래서 데이터가 잘못 덮어써지지는 않는다. 다만 막는 시점이 내 버전 비교(1, 2번)가 아니라 저장(4번)이라서, 내가 만든 409 응답을 거치지 않는다.

내 버전 비교는 "읽기"와 "저장" 사이에 틈이 있다. 그 틈에 다른 요청이 끼어들면 비교가 옛 값을 보고 통과한다.

## 선택지

| 선택지 | 장점 | 단점 |
| --- | --- | --- |
| 1. `@Version`만 두고, 저장할 때 나는 예외를 409로 바꾼다 | 잠금이 없다. 요청이 서로 기다리지 않는다 | 409에 지금 버전(`currentVersion`)을 넣으려면 글을 다시 읽어야 하는데, 예외가 난 트랜잭션은 이미 되돌려지는 중이라 그 밖에서 새로 읽어야 한다. 409를 만드는 길이 두 갈래(비교에서, 저장에서)가 된다 |
| 2. 버전 없이 행 잠금만 쓴다 | 단순하다 | 풀려는 문제를 못 푼다. 잠금은 요청 하나가 처리되는 동안만 유지된다. 에디터를 열어 둔 몇 분 사이에 글이 바뀐 것은 알 수 없다 |
| 3. `@Version`에 행 잠금을 더한다 | 버전 비교가 항상 최신 값을 본다. 409를 만드는 길이 하나다 | 같은 글을 고치는 요청끼리 기다린다. 글을 고치는 모든 곳이 잠금 조회를 써야 한다 |

1번은 해 보지 않았다. 표의 단점은 해 보고 안 것이 아니라 그렇게 될 것으로 본 것이다.

## 고른 것과 이유

3번. 글을 고치는 요청은 글을 읽을 때 행을 잡는다.

```java
// PostRepository. 잠금이 없다면 JpaRepository의 findById로 읽었을 자리다
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("select p from Post p where p.id = :id")
Optional<Post> findForUpdateById(Long id);
```

```java
// AdminPostService. update, publish, unpublish, delete가 모두 이것으로 글을 읽는다
private Post lock(long id) {
    return postRepository.findForUpdateById(id).orElseThrow(PostApiException::notFound);
}
```

실제로 나간 SQL(테스트를 `SPRING_JPA_SHOW_SQL=true`로 돌려서 봤다):

```
select p1_0.id,p1_0.content,...,p1_0.version from post p1_0 where p1_0.id=? for no key update of p1_0
```

`for update`가 아니라 `for no key update`가 나갔다. PostgreSQL에서 `for update`보다 한 단계 약한 잠금이다. 같은 행을 `for no key update`로 읽으려는 다른 요청은 똑같이 기다린다. 차이는 이 행을 가리키는 다른 테이블의 줄(여기서는 `post_tag`)을 넣는 일을 막지 않는다는 것이다. Hibernate가 PostgreSQL에서는 이쪽을 고른다는 것을 SQL을 보고 처음 알았다.

이제 순서가 이렇게 된다.

1. A가 행을 잡고 읽는다. 버전 3. 비교 통과.
2. B가 같은 행을 읽으려다 기다린다.
3. A가 저장하고 트랜잭션을 끝낸다. 버전 4.
4. B가 행을 잡고 읽는다. **버전 4.** 비교에서 3과 달라 409(`currentVersion: 4`).

잠금을 넣은 뒤 같은 테스트: 4개 중 하나만 저장, 셋은 `VERSION_CONFLICT`. 통과.

고른 이유:

- 409 응답이 한 곳(`checkVersion`)에서만 만들어진다. `currentVersion`도 그 자리에서 바로 안다.
- 관리자는 한 명이고 글 하나를 고치는 요청은 수십 밀리초면 끝난다. 기다리는 비용이 사실상 없다.
- `@Version`은 그대로 둔다. 잠금 조회를 쓰지 않는 코드가 생겨도 데이터가 잘못 덮어써지는 것은 `@Version`이 막는다. 버전을 늘리는 일도 Hibernate가 하므로, #72의 초안 API가 글을 고쳐도 버전이 알아서 달라진다.

### 같은 테스트에서 잡은 것 하나 더: 같은 슬러그로 동시에 만들기

새 글을 만들 때는 잡을 행이 아직 없다. 그래서 잠금으로 막을 수 없다. 슬러그가 겹치는지 미리 확인(`existsBySlug`)해도, 같은 슬러그의 요청이 동시에 오면 둘 다 확인을 통과한다. 뒤의 것은 DB의 규칙(`uq_post_slug`)에 걸린다.

```
org.springframework.dao.DataIntegrityViolationException: could not execute statement [ERROR: duplicate key value violates unique constraint "uq_post_slug"
  세부 정보: Key (slug)=(concurrent-create) already exists.] [insert into post (content,created_at,edited_at,published_at,slug,status,summary,title,updated_at,version) values (?,?,?,?,?,?,?,?,?,?)]; SQL [insert into post (...) values (?,?,?,?,?,?,?,?,?,?)]; constraint [uq_post_slug]
```

이쪽은 예외를 409(`SLUG_DUPLICATED`)로 바꾸는 방법을 썼다. 409에 더 넣을 값이 없어서 다시 읽을 필요가 없다.

```java
// AdminPostService
private Post save(Post post) {
    try {
        return postRepository.saveAndFlush(post);
    } catch (DataIntegrityViolationException e) {
        String cause = e.getMostSpecificCause().getMessage();
        if (cause != null && cause.contains(SLUG_UNIQUE_CONSTRAINT)) {
            throw PostApiException.slugDuplicated();
        }
        throw e;
    }
}
```

`saveAndFlush`를 쓰는 이유가 여기에도 있다. 그냥 `save`면 SQL이 트랜잭션이 끝날 때 나가서, 예외가 서비스 메서드 밖에서 난다. 그러면 여기서 잡을 수 없다.

## 감수한 것

- **글을 고치는 모든 곳이 `findForUpdateById`로 읽어야 한다.** 그냥 `findById`로 읽고 고치는 코드가 하나라도 있으면, 그 코드와 동시에 온 요청은 다시 위의 예외로 끝난다. #72의 초안 API가 글을 고칠 때 바로 해당한다. 컴파일러가 잡아 주지 않는다.
- 같은 글을 고치는 요청끼리 기다린다. 앞 요청이 오래 걸리면 뒤 요청도 그만큼 늦는다. 지금은 문제가 될 일이 없다고 봤다.
- 한 요청이 글 두 개를 잡는 일이 생기면 서로를 기다리며 멈출 수 있다(교착). 지금은 요청 하나가 글 하나만 잡아서 해당하지 않는다. 글 여러 개를 한 번에 고치는 기능을 만들 때 다시 본다.
- 슬러그 겹침은 오류 메시지에 규칙의 이름(`uq_post_slug`)이 들어 있는지로 구분한다. 규칙의 이름을 바꾸면 이 코드도 함께 바꿔야 한다.

## 배운 점

- "읽고, 확인하고, 쓴다"는 코드는 읽기와 쓰기 사이에 틈이 있다. 요청을 차례로 보내는 테스트로는 그 틈이 보이지 않는다. 동시에 보내는 테스트를 따로 써야 한다.
- 버전 확인(낙관적 잠금)과 행 잠금(비관적 잠금)은 둘 중 하나를 고르는 것이 아니었다. 맡는 시간이 다르다. 버전은 "읽은 요청"과 "저장하는 요청" 사이(몇 분), 행 잠금은 저장하는 요청 하나가 처리되는 동안(몇 밀리초).
- `@Version`은 데이터가 잘못 덮어써지는 것을 막아 준다. 어떤 응답으로 알릴지는 따로 만들어야 한다.
- 동시 요청 테스트는 한 번에 통과하면 믿기 어렵다. 잠금을 빼고 돌려서 실패하는 것을 본 뒤에야 테스트가 일을 한다는 것을 알았다. 슬러그 쪽도 예외를 바꾸는 코드를 빼고 돌려 실패를 확인했다.
- `@Lock(PESSIMISTIC_WRITE)`가 어떤 SQL이 되는지는 DB마다 다르다. 설명을 쓰기 전에 실제 SQL을 봐야 한다. `for update`라고 적었다가 SQL을 보고 고쳤다.

## 글로 쓸 때 강조할 것

- A와 B의 순서를 잠금 전과 후로 나란히 놓은 그림. 이 글의 핵심이다.
- #70의 동시 로그인 노트와 묶어 "버튼을 두 번 누르면" 시리즈로 쓸 수 있다. 그때는 겪고 나서 고쳤고, 이번에는 미리 막고 테스트로 확인했다.
- 낙관적 잠금과 비관적 잠금을 "어느 쪽이 좋은가"가 아니라 "각자 어느 시간을 맡는가"로 설명하기.
- 일부러 망가뜨려서 테스트가 실패하는지 보는 방법. 짧게라도 넣기.
- 확인하지 않은 것(HTTP 응답이 500인지, 선택지 1번)은 확인한 뒤에 쓰거나 "해 보지 않았다"고 그대로 쓰기.
