-- 회원. 지금은 직접 만들어 둔 관리자 계정의 로그인에만 쓴다.
-- 닉네임, 소셜 로그인, 이메일 인증, 탈퇴에 필요한 칸은 회원 가입을 여는 4단계에서 더한다.

create table member (
    id            bigint generated always as identity primary key,
    -- 로그인 아이디. 처음 넣은 표기 그대로 저장한다. 254는 메일을 받을 수 있는 주소의 최대 길이다.
    email         varchar(254) not null,
    -- 비밀번호를 복원할 수 없게 바꾼 값(해시). 비밀번호 원문은 어디에도 저장하지 않는다.
    -- 맨 앞의 {bcrypt}는 바꾼 방법의 이름이다. 방법을 바꾸더라도 옛 값을 계속 확인할 수 있게 값에 함께 적는다.
    password_hash varchar(200) not null,
    -- 관리자 여부. 화면이나 API로 바꾸는 길을 두지 않는다. DB에서 직접 바꾼다.
    is_admin      boolean      not null default false,
    created_at    timestamptz  not null default now(),
    -- 계정을 DB에 직접 넣기 때문에, 앞뒤에 공백이 섞인 이메일은 DB가 막는다. 그런 이메일로는 로그인할 수 없다.
    constraint ck_member_email_trimmed check (email <> '' and email = btrim(email))
);

-- 이메일은 대소문자를 구분하지 않고 같은지 비교한다. Hong@Example.com과 hong@example.com은 같은 계정이다.
-- 태그 이름(V2)과 같은 방식이다. 칸의 값은 그대로 두고, 비교할 때만 DB의 lower()를 쓴다.
-- 로그인할 때 이메일로 회원을 찾는 조회에도 이 색인이 쓰인다.
create unique index uq_member_email_lower on member (lower(email));
