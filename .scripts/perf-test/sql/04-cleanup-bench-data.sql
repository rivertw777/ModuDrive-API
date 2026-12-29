-- 벤치 드라이브는 namespace.quota_bytes로 구분하므로 실제 드라이브가 같은 값을 쓰지 않는지 먼저 확인한다
-- select quota_bytes, count(*) from namespace group by 1
begin;
create temp table bn as select id, user_id from namespace where quota_bytes in (1000000000000000, 1000000000000, 10485760, 1572864);
create temp table bf as select f.id from file f join bn on bn.id = f.namespace_id;
delete from file_version_block where version_id in (select v.id from file_version v join bf on bf.id = v.file_id);
delete from file_version where file_id in (select id from bf);
delete from file_share where file_id in (select id from bf);
delete from file_favorite where file_id in (select id from bf);
delete from file_access where file_id in (select id from bf);
delete from block where owner_id in (select user_id from bn);
delete from file where id in (select id from bf);
delete from namespace where id in (select id from bn);
commit;
