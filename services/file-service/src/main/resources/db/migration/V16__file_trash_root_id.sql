alter table file add column trash_root_id uuid;

-- 같은 시각에 버린 가장 위의 폴더를 루트로 보고, 그런 폴더가 없으면 자기 자신이 루트다
with directory as materialized (
    select id, namespace_id, trashed_at,
           case when path = '/' then '/' || name else path || '/' || name end || '/' as prefix
    from file
    where status = 'TRASHED' and is_directory
), root as (
    select distinct on (f.id) f.id, d.id as root_id
    from file f
    join directory d on d.namespace_id = f.namespace_id and d.trashed_at = f.trashed_at
        and starts_with(f.path || '/', d.prefix)
    where f.status = 'TRASHED'
    order by f.id, char_length(d.prefix)
)
update file f
set trash_root_id = coalesce((select root_id from root where root.id = f.id), f.id)
where f.status = 'TRASHED';
