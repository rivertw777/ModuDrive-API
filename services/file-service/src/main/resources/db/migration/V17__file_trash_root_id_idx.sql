create index concurrently if not exists ix_file_trash_root_id on file (trash_root_id) where status = 'TRASHED';
