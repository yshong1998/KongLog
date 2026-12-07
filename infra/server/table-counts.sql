-- 테이블마다 줄 수를 센다. 백업으로 되살린 DB가 원래 DB와 같은지 견줄 때 양쪽에서 돌린다.
-- 테이블 이름을 몰라도 돌도록 public 스키마의 테이블을 모두 찾아 하나씩 센다.
-- 쓰는 방법은 infra/README.md의 "DB 백업과 복구"에 있다. 결과는 "테이블 이름|줄 수"가 한 줄씩 나온다.
--   psql --username <계정> --dbname <DB 이름> --no-align --tuples-only < infra/server/table-counts.sql
SELECT table_name,
       (xpath('/row/n/text()',
              query_to_xml(format('SELECT count(*) AS n FROM %I.%I', table_schema, table_name),
                           false, true, '')))[1]::text::bigint AS row_count
FROM information_schema.tables
WHERE table_schema = 'public'
  AND table_type = 'BASE TABLE'
ORDER BY table_name;
