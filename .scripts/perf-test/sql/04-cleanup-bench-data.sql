-- Deletes the benchmark drives and everything under them (scenario.sh cleanup).
-- Bench drives are told apart by namespace.quota_bytes: 1e15 (cascade/contend), 1e12 (perm), 10MiB and 1.5MiB (quota/run.sh).
-- quota/bulk.sh drives use the real default quota (20GiB) and aren't matched: delete them by the user_ids in bulk-users.
-- S3 objects uploaded by quota/race.py remain (LocalStack clears them on restart).
-- Check first that no real drive shares these quotas:  select quota_bytes, count(*) from namespace group by 1;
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
