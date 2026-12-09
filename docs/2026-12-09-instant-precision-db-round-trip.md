---
title: "저장한 직후의 시각과 다시 읽은 시각이 달랐다: DB는 100만분의 1초까지만 저장한다"
date: 2026-12-09
stage: 3
type: 결정
tags: [Java, Instant, PostgreSQL, timestamptz, JPA, PreUpdate]
status: 메모
related: 이슈 #71, 풀 리퀘스트 #97(9011d19), backend/src/main/java/my/konglog/post/Post.java, backend/src/main/java/my/konglog/post/AdminPostService.java, backend/src/test/java/my/konglog/post/PostRepositoryTest.java
---

## 한 줄 요약

자바의 `Instant.now()`는 PostgreSQL이 저장하는 단위(100만분의 1초)보다 잘게 시각을 준다. 그대로 저장하면 저장 직후에 내려준 값과 나중에 다시 읽은 값이 다르다. 시각을 만드는 곳에서 100만분의 1초로 잘라 넣었고, 그러려고 마지막 수정 시각을 JPA가 자동으로 넣던 것(`@PreUpdate`)을 직접 넣는 방식으로 바꿨다.

## 상황

#71의 관리자 글 API는 글을 만들거나 고친 뒤 그 글을 응답으로 돌려준다. 응답에 마지막 수정 시각(`updatedAt`), 발행일(`publishedAt`), 수정일(`editedAt`)이 들어 있다. 에디터는 저장한 뒤 이 응답으로 화면을 맞춘다.

전에는 글을 바꾸는 API가 없었다. 시각은 저장한 뒤 다른 요청이 DB에서 읽어 내려주기만 했다. 이번에 처음으로 "방금 메모리에서 만든 시각"을 그대로 응답에 싣게 됐다.

마지막 수정 시각은 엔티티가 저장될 때 JPA가 넣고 있었다.

```java
// Post. 고치기 전
@PrePersist
void onCreate() {
    Instant now = Instant.now();
    createdAt = now;
    updatedAt = now;
}

@PreUpdate
void onUpdate() {
    updatedAt = Instant.now();
}
```

## 겪은 것

이 문제는 겪기 전에 예상해서 처음부터 막았다. 이 노트를 쓰면서 정말 그런지 임시 테스트로 재현했다(임시 테스트는 지웠다).

글을 저장하고, 자르지 않은 `Instant.now()`를 마지막 수정 시각에 넣어 저장한 뒤, 메모리의 값과 DB에서 다시 읽은 값을 찍었다. 5번 했다.

```
PROBE in-memory=2026-12-09T08:17:47.284227300Z reloaded=2026-12-09T08:17:47.284227Z same=false
PROBE in-memory=2026-12-09T08:17:47.340756700Z reloaded=2026-12-09T08:17:47.340757Z same=false
PROBE in-memory=2026-12-09T08:17:47.346821Z reloaded=2026-12-09T08:17:47.346821Z same=true
PROBE in-memory=2026-12-09T08:17:47.352439100Z reloaded=2026-12-09T08:17:47.352439Z same=false
PROBE in-memory=2026-12-09T08:17:47.360064300Z reloaded=2026-12-09T08:17:47.360064Z same=false
```

- 5번 중 4번이 달랐다.
- 이 컴퓨터(Windows 11, Java 25)의 `Instant.now()`는 소수점 아래 7자리까지 값이 있었다(1000만분의 1초).
- DB에서 다시 읽은 값은 6자리다.
- **DB는 남는 자리를 버리지 않고 반올림했다.** 둘째 줄: `.340756700`이 `.340757`이 됐다. 다시 읽은 값이 저장한 값보다 미래다.
- 셋째 줄은 7번째 자리가 마침 0이라 같았다. 열 번에 한 번쯤은 우연히 같다. 그래서 테스트가 "가끔만" 실패하는 종류다.

API로 보면 이렇게 된다. 같은 글인데 두 응답의 `updatedAt`이 다르다.

```
POST /api/admin/posts     -> "updatedAt": "2026-12-09T08:17:47.340756700Z"
GET  /api/admin/posts/27  -> "updatedAt": "2026-12-09T08:17:47.340757Z"
```

(위 두 줄은 재현 결과의 값을 응답 모양에 넣어 본 것이다. 자르지 않은 코드로 API를 실제로 불러 보지는 않았다.)

## 원인

- 자바의 `Instant`는 10억분의 1초(나노초)까지 담을 수 있다. `Instant.now()`가 실제로 몇 자리까지 채우는지는 운영체제에 따라 다르다. 이 컴퓨터에서는 7자리였다. 리눅스(배포 환경)에서 몇 자리인지는 확인하지 않았다.
- PostgreSQL의 `timestamptz`는 100만분의 1초(마이크로초)까지 저장한다. 더 잘게 주면 반올림한다.
- JPA는 저장한 뒤 엔티티의 값을 DB에서 다시 읽어 맞추지 않는다. 메모리에는 잘게 쪼갠 값이 그대로 남는다.

## 선택지

| 선택지 | 장점 | 단점 |
| --- | --- | --- |
| 1. `@PrePersist`, `@PreUpdate` 안에서 잘라 넣는다 | 코드가 두 줄만 바뀐다. 마지막 수정 시각을 넣는 것을 잊을 수 없다 | 마지막 수정 시각만 해결된다. 발행일과 수정일은 서비스가 만든 시각이라 따로 잘라야 한다. 한 번의 저장에 시각이 두 개(서비스가 만든 것, 저장할 때 JPA가 만든 것) 생긴다 |
| 2. 저장한 뒤 DB에서 다시 읽어 응답을 만든다 | 응답이 항상 DB의 값과 같다 | 저장할 때마다 조회가 한 번 더 나간다 |
| 3. 서비스가 자른 시각 하나를 만들어 엔티티의 메서드에 넘긴다. `@PreUpdate`는 없앤다 | 한 번의 저장에 시각이 하나다. 발행일, 수정일, 마지막 수정 시각이 같은 값이다. 테스트에서 시각을 정해 넣을 수 있다 | 글을 바꾸는 메서드마다 마지막 수정 시각을 직접 넣어야 한다. 잊으면 조용히 틀린다 |

## 고른 것과 이유

3번.

```java
// AdminPostService
/** 지금 시각. DB가 저장하는 단위(100만분의 1초)에 맞춘다. 그래야 응답의 값과 다시 읽은 값이 같다. */
private static Instant now() {
    return Instant.now().truncatedTo(ChronoUnit.MICROS);
}
```

```java
// Post. 고친 뒤. 글을 바꾸는 메서드가 시각을 받아 적는다
public void publish(Instant now) {
    if (status == PostStatus.PUBLISHED) {
        return;
    }
    ...
    this.status = PostStatus.PUBLISHED;
    if (publishedAt == null) {
        this.publishedAt = now;
    }
    this.updatedAt = now;
}

@PrePersist
void onCreate() {
    // DB는 시각을 100만분의 1초까지만 저장한다. 그보다 잘게 적어 두면 저장한 직후의 값과 다시 읽은 값이 다르다.
    Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
    createdAt = now;
    updatedAt = now;
}
// @PreUpdate는 없앴다
```

처음 저장할 때 넣는 `@PrePersist`는 남겼다. 새 글은 만드는 길이 `Post.draft()` 하나라서 잊을 일이 없고, 테스트들이 `Post.draft()`만으로 글을 만들고 있어서 그대로 두는 편이 바뀌는 것이 적었다.

이유:

- 글을 한 번 고치면 시각 세 개가 함께 바뀔 수 있다(게시하면 발행일과 마지막 수정 시각, 본문을 고치면 수정일과 마지막 수정 시각). 이 값들이 서로 몇 밀리초씩 다르면 "수정일이 마지막 수정 시각보다 앞선다" 같은 이상한 모양이 된다. 하나를 넘기면 같다.
- 버림(`truncatedTo`)이라서 DB에 들어갈 때 반올림될 자리가 남지 않는다. DB가 값을 건드리지 않는다.
- 태그만 바꾼 경우가 걱정이었다. 글의 칸은 그대로고 `post_tag` 테이블만 바뀌는데, 이때 `@PreUpdate`가 불리는지 확신이 없었다. **확인해 보지는 않았다.** 직접 넣으면 이 질문 자체가 없어진다. `update()`가 마지막 수정 시각을 바꾸므로 글의 행이 항상 바뀌고, 그래서 버전(`@Version`)도 항상 늘어난다.

이 변경으로 기존 테스트 하나를 고쳤다. 과거 시각을 넘겨 게시한 뒤 "마지막 수정 시각이 전보다 뒤"인지 보던 테스트다. 이제 넘긴 시각이 그대로 마지막 수정 시각이 되므로, "넘긴 시각과 같다"로 바꿨다.

```java
// PostRepositoryTest. 고치기 전
found.publish(Instant.parse("2026-11-21T09:00:00Z"));
...
assertThat(updated.getUpdatedAt()).isAfter(before);

// 고친 뒤
Instant now = found.getUpdatedAt().plusSeconds(60);
found.publish(now);
...
assertThat(updated.getUpdatedAt()).isEqualTo(now);
```

응답이 같은지는 API 테스트가 본다. 만들 때와 고칠 때 받은 응답을 다시 읽은 응답과 통째로 비교한다.

```java
// AdminPostApiTest
// 만들 때 받은 응답과 다시 읽은 응답이 같다. 시각도 같다.
assertThat(jsonMapper.readTree(read)).isEqualTo(jsonMapper.readTree(created));
```

## 감수한 것

- 글을 바꾸는 메서드를 새로 만들 때 `this.updatedAt = now;`를 잊으면 마지막 수정 시각이 옛 값으로 남는다. 오류가 나지 않는다. 관리 목록의 정렬이 틀어지고, 글의 칸이 하나도 안 바뀐 경우(태그만 바꾼 경우)에는 버전도 안 늘 수 있다. `Post` 클래스 설명에 적어 두었고, 메서드마다 테스트로 본다.
- 엔티티의 메서드를 부를 때마다 시각을 넘겨야 한다. 자르지 않은 `Instant.now()`를 넘기는 것을 막는 장치는 없다. 지금은 서비스의 `now()` 한 곳에서만 만든다.
- 다시 검토할 조건: 글 말고 다른 엔티티에도 같은 일이 생기면, 시각을 만드는 곳을 하나로 모은다(스프링이 주입해 주는 시계 등).

## 배운 점

- 저장한 값과 다시 읽은 값이 같다고 가정하면 안 되는 타입이 있다. 시각이 그렇다. DB가 저장할 수 있는 단위를 넘는 값은 조용히 바뀐다.
- PostgreSQL은 넘치는 자리를 버리지 않고 반올림한다. "DB에서 읽은 값이 저장한 값보다 미래"일 수 있다.
- 값이 바뀌는 것이 문제가 되는 때는 "저장한 직후의 메모리 값"을 밖으로 내보낼 때다. 읽기만 하던 동안에는 드러나지 않았다.
- 열 번에 한 번은 우연히 같다. 한 번 돌려서 통과했다고 괜찮은 것이 아니다.
- 운영체제마다 `Instant.now()`가 채우는 자릿수가 다르다. 내 컴퓨터에서 되는 것이 서버에서도 되는지는 따로 봐야 한다.

## 글로 쓸 때 강조할 것

- 재현 결과 다섯 줄을 그대로 보여 주기. 특히 반올림된 둘째 줄과 우연히 같은 셋째 줄.
- "읽기 API만 있을 때는 없던 문제가 쓰기 API를 만들자 생겼다"는 흐름.
- 세 선택지를 표로. 1번(가장 적게 고치는 방법)을 고르지 않은 이유를 솔직하게: 시각이 두 개 생기는 것, 그리고 태그만 바꿀 때 `@PreUpdate`가 불리는지 확인하지 않고 피해 간 것.
- 글로 옮기기 전에 확인할 것: 태그만 바꿨을 때 `@PreUpdate`가 불리는지, 리눅스에서 `Instant.now()`가 몇 자리인지.
