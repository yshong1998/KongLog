-- 관리자 글 API(#71)에 필요한 변경 두 가지.

-- 1. 초안은 슬러그 없이 저장할 수 있다. 제목만 있으면 초안이 된다.
--    게시 글에는 슬러그가 꼭 있어야 한다. 독자가 /posts/{slug}로 읽기 때문이다.
--    슬러그가 비어 있는 초안이 여럿 있어도 uq_post_slug에 걸리지 않는다. 비어 있는 값끼리는 같다고 보지 않는다.
alter table post alter column slug drop not null;

alter table post add constraint ck_post_published_slug check (status <> 'PUBLISHED' or slug is not null);

-- 2. 버전. 글이 바뀔 때마다 1씩 늘어난다.
--    에디터가 글을 읽을 때 받은 버전을 저장할 때 함께 보내고, 그 사이 다른 곳(초안 API 등)에서 글이 바뀌었으면
--    버전이 달라져 있어서 알 수 있다.
alter table post add column version bigint not null default 0;

-- 참고: published_at은 이제 "처음 게시한 시각"이다. 게시를 취소해도 지우지 않는다.
-- 다시 게시할 때 처음 날짜를 유지하기 위해서다. V1의 "초안일 때는 비어 있다"는 설명은 한 번도 게시하지 않은
-- 초안에만 맞다. 게시 중인지는 status로 판단한다.
