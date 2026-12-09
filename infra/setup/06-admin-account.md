# 6. 관리자 계정

서버의 DB에 관리자 계정을 한 줄 넣는 순서입니다. 서버에는 계정을 만들거나 관리자 권한을 주는 기능이 없어서, 사람이 DB에 직접 넣습니다(이슈 #70에서 정했습니다). 한 번만 합니다.

- 회원 테이블(`member`)이 생긴 뒤에 합니다. 테이블은 로그인 기능이 든 백엔드(풀 리퀘스트 #77)가 서버에 처음 뜰 때 만들어집니다.
- 계정을 넣기 전에도 블로그는 정상으로 열립니다. 로그인만 되지 않습니다.
- 백업으로 되살린 서버에서는 하지 않습니다. 계정이 백업에 들어 있습니다([README.md](../README.md)의 "새 서버에 되살리기").
- 내 컴퓨터의 로컬 DB에 넣는 방법은 [backend/README.md](../../backend/README.md)의 "관리자 계정 만들기"에 있습니다. 여기에는 서버에서 하는 방법을 적습니다.

비밀번호, 해시(비밀번호를 복원할 수 없게 바꾼 값), 관리자 이메일은 어디에도 적지 않습니다. 대화, 이슈, 문서에 붙이지 않습니다.

## 남지 않게 한 곳

비밀번호와 해시는 화면에 넣는 순간 여러 곳에 기록으로 남을 수 있습니다. 아래 순서는 그 자리를 하나씩 막아 둔 것입니다. 명령을 바꿔 쓸 때 이 표를 봅니다.

| 남을 수 있는 곳 | 막은 방법 |
| --- | --- |
| 터미널의 명령 기록(내 컴퓨터의 PowerShell, 서버의 `~/.bash_history`) | 비밀번호와 해시를 명령 줄에 쓰지 않습니다. 비밀번호는 도구가 물을 때, 해시는 DB에 접속한 화면이 물을 때 넣습니다 |
| DB에 접속한 화면(psql)의 명령 기록 | 접속할 때 `--set=HISTFILE=/dev/null`을 붙입니다. 붙이지 않으면 `db` 컨테이너 안의 `/root/.psql_history`에 친 줄이 모두 남습니다 |
| DB의 로그(`docker compose logs db`) | 접속한 뒤 `set log_min_messages = panic;`을 먼저 돌립니다. 돌리지 않으면 넣기가 실패했을 때 그 문장이나 넣으려던 줄이 해시째로 로그에 남습니다 |
| 저장소, 이슈, 풀 리퀘스트, 대화 | 붙이지 않습니다. 출력을 옮길 때는 해시와 이메일을 지우고 옮깁니다 |

터미널 명령 줄에 해시를 쓰면 기록에 남는 것 말고도, `$` 뒤의 글자를 터미널이 다른 값으로 바꿔서 틀린 해시가 들어갑니다.

## 1. 비밀번호를 해시로 바꾸기

먼저 비밀번호를 정합니다. 블로그의 로그인 화면에서 관리자 이메일과 함께 넣을 비밀번호입니다. 지금 새로 짓습니다.

- 서버의 DB 비밀번호, AWS나 GitHub의 비밀번호와는 다른 것입니다. 그것들과 같은 값을 쓰지 않습니다.
- 원문을 기억해 둬야 합니다. 로그인할 때마다 원문을 넣습니다. 비밀번호 관리 프로그램에 넣어 두는 것을 권합니다.
- 서버에는 해시만 들어가고, 해시에서 원문을 되찾을 수 없습니다. 잊으면 아래 "비밀번호를 바꿀 때"대로 새로 넣습니다.
- 길게 짓습니다. 해시가 새더라도 긴 비밀번호는 알아내기 어렵습니다.

내 컴퓨터에서 합니다. 서버에서 하면 서버가 이미지를 하나 더 받아야 합니다. Docker Desktop이 켜져 있어야 하고, PowerShell에서 돌립니다.

```bash
docker run --rm -it httpd:2.4-alpine htpasswd -nBC 10 admin
```

정한 비밀번호를 두 번 묻습니다. 입력한 글자는 화면에 보이지 않습니다. 끝나면 아래 모양의 한 줄이 나옵니다.

```
admin:$2y$10$...
```

- `admin:` 뒤의 `$2y$10$`부터 줄 끝까지가 해시입니다. 60자입니다.
- 3번에서 붙여 넣을 때까지 이 창을 닫지 않습니다.

| 부분 | 뜻 |
| --- | --- |
| `httpd:2.4-alpine` | `htpasswd` 도구가 들어 있는 이미지. 해시를 만드는 데만 쓰고 바로 사라집니다(`--rm`) |
| `-n` | 결과를 파일에 쓰지 않고 화면에 냅니다 |
| `-B`, `-C 10` | bcrypt라는 방식으로, 계산을 2의 10제곱 번 되풀이해 만듭니다 |
| `admin` | 이 도구가 요구하는 자리 채우기입니다. 쓰이지 않습니다 |

## 2. 서버의 DB에 접속하기

서버에 접속합니다([2. Lightsail 서버](02-lightsail-server.md)의 "접속").

```bash
ssh -i <비밀 키 파일> ubuntu@konglog.my
```

서버에서 DB에 접속합니다. 한 줄입니다.

```bash
cd ~/konglog
docker compose -f infra/server/compose.yaml exec db sh -c 'psql --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" --set=HISTFILE=/dev/null --pset=pager=off'
```

`konglog=#`처럼 DB 이름 뒤에 `=#`가 붙은 줄이 나오면 접속된 것입니다. 여기부터 4번까지는 이 화면에서 합니다.

| 부분 | 뜻 |
| --- | --- |
| `exec db` | 돌고 있는 `db` 컨테이너 안에서 명령을 돌립니다. DB의 포트는 밖에 열려 있지 않아서 이 길로만 들어갑니다 |
| `"$POSTGRES_USER"`, `"$POSTGRES_DB"` | 컨테이너가 알고 있는 계정과 DB 이름을 씁니다. 명령에 값을 적지 않아도 되고, 비밀번호도 묻지 않습니다 |
| `--set=HISTFILE=/dev/null` | 이 화면에서 친 줄을 기록 파일에 남기지 않습니다 |
| `--pset=pager=off` | 긴 출력을 한 화면씩 끊어 보여 주는 기능을 끕니다. 켜져 있으면 출력 끝에서 `q`를 누를 때까지 멈춰 있습니다 |

회원 테이블이 있는지 봅니다.

```
\d member
```

`email`, `password_hash`, `is_admin`이 든 표가 나오면 됩니다. `Did not find any relation named "member".`가 나오면 로그인 기능이 든 백엔드가 아직 서버에 뜨지 않은 것입니다. `\q`로 나가서 배포부터 봅니다.

## 3. 계정 넣기

아래 네 가지를 **한 줄씩** 붙여 넣습니다. 여러 줄을 한꺼번에 붙이면 뒷줄이 묻는 말의 답으로 들어갑니다.

1. 이 접속에서 생긴 오류를 DB의 로그에 남기지 않게 합니다. `SET`이 나옵니다. 이 접속에만 해당하고, 나가면 원래대로입니다.

   ```sql
   set log_min_messages = panic;
   ```

2. 이메일을 묻게 합니다. `이메일:` 뒤에 관리자 이메일을 쓰고 Enter를 누릅니다. 앞뒤에 빈칸을 넣지 않습니다.

   ```
   \prompt '이메일: ' email
   ```

3. 해시를 묻게 합니다. `해시:` 뒤에 1번 창의 해시를 붙여 넣고 Enter를 누릅니다. `admin:`은 빼고 `$2y$10$`부터 줄 끝까지입니다.

   ```
   \prompt '해시: ' hash
   ```

4. 넣습니다. `INSERT 0 1`이 나오면 들어간 것입니다.

   ```sql
   insert into member (email, password_hash, is_admin) values (:'email', '{bcrypt}' || :'hash', true);
   ```

- `:'email'`과 `:'hash'`는 2번과 3번에서 답한 값으로 바뀌는 자리입니다. 값을 문장에 직접 써넣지 않아도 됩니다.
- `'{bcrypt}' ||`는 해시 앞에 `{bcrypt}`를 붙입니다. 백엔드가 이 표시를 보고 어떤 방식의 해시인지 압니다.
- 답을 잘못 넣었으면 그 번호를 다시 하면 됩니다. 나중에 답한 값이 남습니다.

## 4. 들어갔는지 확인하기

같은 화면에서 이어서 합니다.

```sql
select is_admin, left(password_hash, 12) as hash_start, length(password_hash) as hash_length from member where lower(email) = lower(:'email');
```

아래와 한 글자도 다르지 않으면 됩니다. 해시는 앞의 12자만 봅니다.

```
 is_admin |  hash_start  | hash_length
----------+--------------+-------------
 t        | {bcrypt}$2y$ |          68
(1 row)
```

- `hash_length`가 68이 아니면 해시가 잘렸거나 빈칸이 붙은 것입니다. 아래 "걸리는 곳"대로 고칩니다.
- `(0 rows)`면 들어가지 않은 것입니다. 3번의 4에서 나온 메시지를 봅니다.

관리자가 한 명인지도 봅니다. `1`이 나와야 합니다.

```sql
select count(*) from member where is_admin;
```

나갑니다.

```
\q
```

## 5. 치우기

- 서버에서 `exit`로 나갑니다.
- 1번의 PowerShell 창을 닫습니다. 화면에 해시가 남아 있습니다.
- 해시를 복사했으니 다른 글자를 아무거나 복사해 덮어씁니다. 윈도우의 클립보드 기록(`Win + V`)을 켜 두었으면 거기서도 지웁니다.

로그인이 되는지는 브라우저에서 `https://konglog.my/login`을 열어 봅니다. 헤더에 로그인 버튼이 없어서 주소로 직접 들어갑니다([frontend/README.md](../../frontend/README.md)의 "로컬에서 로그인해 보기").

## 걸리는 곳

| 나온 것 | 뜻과 할 일 |
| --- | --- |
| `cannot attach stdin to a TTY-enabled container because stdin is not a terminal`, `the input device is not a TTY` (1번) | 글자를 받을 수 없는 창에서 돌렸습니다. PowerShell에서 돌립니다 |
| `Did not find any relation named "member".` | 회원 테이블이 없습니다. 로그인 기능이 든 백엔드가 서버에 떴는지 봅니다 |
| `syntax error at or near ":"` | 2번이나 3번을 건너뛰었거나, 여러 줄을 한꺼번에 붙였습니다. 3번의 2부터 한 줄씩 다시 합니다 |
| `duplicate key value violates unique constraint "uq_member_email_lower"` | 그 이메일의 계정이 이미 있습니다. 이메일은 대소문자를 구분하지 않습니다. 비밀번호를 바꾸려던 것이면 아래 "비밀번호를 바꿀 때"대로 합니다 |
| `violates check constraint "ck_member_email_trimmed"` | 이메일이 비었거나 앞뒤에 빈칸이 있습니다. 3번의 2부터 다시 합니다. 이 메시지의 다음 줄(`Failing row contains ...`)에는 해시가 그대로 나오므로 화면을 다른 곳에 옮기지 않습니다 |
| `violates check constraint "ck_member_email_no_control_chars"` | 이메일에 탭이나 줄바꿈 같은 보이지 않는 글자가 섞였습니다. 다른 곳에서 복사해 붙였을 때 생깁니다. 3번의 2부터 다시 하고, 이메일은 직접 칩니다. 다음 줄에 해시가 나오는 것은 위와 같습니다 |
| `hash_length`가 68이 아님 | 해시가 잘못 들어갔습니다. 3번의 3을 다시 한 뒤, 아래 "비밀번호를 바꿀 때"의 `update` 줄을 돌립니다 |
| `permission denied to set parameter "log_min_messages"` | 접속한 DB 계정이 모든 권한을 가진 계정이 아닙니다. 서버의 `.env`에 넣은 `POSTGRES_USER`는 DB를 처음 띄울 때 그런 계정으로 만들어지므로 나오지 않아야 합니다 |
| 화면 아래에 `(END)`나 `:`만 보이고 멈춤 | 긴 출력을 끊어 보여 주는 기능이 켜져 있습니다. `q`를 누릅니다. 2번의 `--pset=pager=off`를 빼고 접속했을 때 나옵니다 |

## 비밀번호를 바꿀 때

1번으로 새 해시를 만들고, 2번으로 접속하고, 3번의 1~3을 한 뒤 4 대신 아래 두 줄을 차례로 돌립니다.

```sql
update member set password_hash = '{bcrypt}' || :'hash' where lower(email) = lower(:'email');
```

`UPDATE 1`이 나오면 바뀐 것입니다. 이어서 그 이메일로 로그인해 있던 세션을 지웁니다.

```sql
delete from spring_session where lower(principal_name) = lower(:'email');
```

`DELETE` 뒤의 숫자는 지운 세션의 수입니다. 로그인해 있던 곳이 없으면 `DELETE 0`입니다. 끝으로 4번으로 확인합니다.

- 세션을 지우지 않으면 예전 비밀번호로 로그인해 있던 브라우저가 계속 로그인된 채로 있습니다. 기다려도 끝나지 않습니다.
- 순서를 지킵니다. 세션을 먼저 지우면 비밀번호를 바꾸기 전까지 예전 비밀번호로 다시 로그인할 수 있습니다.
- 이유와 자세한 설명, 관리자 권한을 바꾸거나 계정을 지우는 문장은 [backend/README.md](../../backend/README.md)의 "비밀번호나 관리자 여부를 바꿀 때, 계정을 지울 때"에 있습니다. 접속은 2번의 명령으로 합니다.

## 한 기록

2026-12-09에 순서를 적었습니다. 이때까지 서버에서는 아무것도 하지 않았습니다. 아래는 모두 내 컴퓨터(Docker 29.9.2, Compose 5.6.1)에서 한 것입니다.

- 서버용 구성(`server/compose.yaml`)의 `db`와 `backend`만 다른 이름으로 따로 띄웠습니다. 백엔드는 `main`의 커밋으로 만들어진 이미지를 보관소에서 받았습니다. 처음에는 `9d36cb0`(테이블 변경 `v4`까지)으로 했고, 하는 사이에 #89가 합쳐져서 `3bbe4e9`(`v5`까지)로 한 번 더 했습니다. 두 번 모두 빈 DB에 `member` 테이블이 생겼습니다.
- 2번의 접속 명령과 3번, 4번, "비밀번호를 바꿀 때"의 줄을 그대로 돌렸습니다. 사람이 치는 것처럼 한 줄씩 넣었고, 버리는 비밀번호로 만든 해시를 썼습니다. `INSERT 0 1`, 4번의 표, `UPDATE 1`, `DELETE 0`이 나왔고, 들어간 값이 만든 해시와 같았습니다. 로그인한 세션이 없는 DB여서 세션이 실제로 지워지는 것은 보지 못했습니다.
- `--set=HISTFILE=/dev/null`을 붙이지 않고 접속하면 컨테이너 안에 `/root/.psql_history`가 생기고 친 줄이 들어 있었습니다. 붙이면 파일이 생기지 않았습니다.
- 아무 설정 없이 같은 이메일을 두 번 넣으면 DB의 로그에 `STATEMENT:` 줄로 문장 전체가 해시째 남았습니다. `set log_min_error_statement = panic;`만 돌렸을 때는 그 줄은 사라졌지만, 이메일 끝에 빈칸을 붙여 실패시키면 `DETAIL:  Failing row contains (...)` 줄에 해시가 남았습니다. `set log_min_messages = panic;`을 돌린 접속에서는 두 경우 모두 로그에 아무것도 남지 않았습니다. 그래서 뒤의 것을 골랐습니다.
- `--pset=pager=off` 없이 `\d member`를 돌리자 출력을 끊어 보여 주는 기능이 켜져 멈췄습니다.
- "걸리는 곳"의 메시지는 실제로 나온 것을 옮겼습니다. `permission denied to set parameter`는 권한이 없는 DB 계정을 따로 만들어 냈습니다. `the input device is not a TTY` 하나만 겪지 못하고 기억으로 적었습니다.

확인하지 못한 것입니다.

- 1번의 명령이 PowerShell에서 비밀번호를 두 번 묻는 것. 사람이 앉아 있는 터미널이 있어야 해서 해 보지 못했습니다. 비밀번호를 명령 줄에 주는 다른 옵션(`-b`)으로 돌려 출력의 모양(`admin:` 뒤에 60자)만 봤습니다.
- 서버에서 하는 것 전부. 서버의 `member` 테이블이 생겼는지도 보지 못했습니다.
- 넣은 계정으로 로그인이 되는 것.
